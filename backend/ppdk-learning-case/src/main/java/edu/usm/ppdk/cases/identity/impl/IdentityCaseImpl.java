package edu.usm.ppdk.cases.identity.impl;

import edu.usm.ppdk.api.dto.*;
import edu.usm.ppdk.cases.common.CaseTransactions;
import edu.usm.ppdk.cases.identity.IIdentityCase;
import edu.usm.ppdk.cases.identity.IIdentitySeedCase;
import edu.usm.ppdk.domain.identity.adapter.port.ICredentialPort;
import edu.usm.ppdk.domain.identity.model.aggregate.BrowserSessionAggregate;
import edu.usm.ppdk.domain.identity.model.valobj.SessionModeVO;
import edu.usm.ppdk.domain.identity.model.valobj.UsernameVO;
import edu.usm.ppdk.domain.identity.service.IAuthenticationService;
import edu.usm.ppdk.domain.identity.service.ISessionService;
import edu.usm.ppdk.domain.identity.service.ITeacherSeedService;
import edu.usm.ppdk.domain.identity.service.impl.LoginAttemptLimiter;
import edu.usm.ppdk.types.common.TeacherId;
import edu.usm.ppdk.types.exception.BusinessException;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Set;

/** 复用 CaseTransactions 与领域服务（ISessionService / ITeacherSeedService），不直接持有仓储实现（BE-15）。 */
@Service
@Profile("db")
public class IdentityCaseImpl implements IIdentityCase, IIdentitySeedCase {
    private final CaseTransactions transactions;
    private final ICredentialPort credentials;
    private final ISessionService policy;
    private final IAuthenticationService authentication;
    private final ITeacherSeedService teacherSeeds;
    private final LoginAttemptLimiter limiter;
    private final Clock clock;

    public IdentityCaseImpl(CaseTransactions transactions, ICredentialPort credentials,
                            ISessionService policy, IAuthenticationService authentication,
                            ITeacherSeedService teacherSeeds, LoginAttemptLimiter limiter, Clock clock) {
        this.transactions = transactions;
        this.credentials = credentials;
        this.policy = policy;
        this.authentication = authentication;
        this.teacherSeeds = teacherSeeds;
        this.limiter = limiter;
        this.clock = clock;
    }

    public SessionSecurityDTO inspect(String credential) {
        return policy.current(credentials.hash(credential), false)
                .map(s -> new SessionSecurityDTO(view(s), s.csrfSecret()))
                .orElse(new SessionSecurityDTO(anonymousView(), null));
    }

    public IdentityResultDTO readCsrf(String credential) {
        if (credential != null) {
            var existing = policy.current(credentials.hash(credential), false);
            if (existing.isPresent()) {
                var session = existing.get();
                policy.recordSuccessfulRequest(session);
                return new IdentityResultDTO(view(session), session.csrfSecret(), null, false);
            }
        }
        return transactions.execute(() -> {
            var existing = policy.current(credentials.hash(credential), false);
            if (existing.isPresent()) {
                var session = existing.get();
                policy.recordSuccessfulRequest(session);
                return new IdentityResultDTO(view(session), session.csrfSecret(), null, false);
            }
            var created = policy.createAnonymous();
            return new IdentityResultDTO(anonymousView(), created.session().csrfSecret(), created.credential(), false);
        });
    }

    public IdentityResultDTO readSession(String credential) {
        var existing = policy.current(credentials.hash(credential), false);
        if (existing.isEmpty()) return new IdentityResultDTO(anonymousView(), null, null, credential != null);
        return new IdentityResultDTO(view(existing.get()), null, null, false);
    }

    public IdentityResultDTO login(CallerSecurityDTO caller, LoginRequestDTO request, String sourceIp) {
        // 认证与 BCrypt(cost=12) 在数据库写事务与 FOR UPDATE 行锁之外执行，避免高并发登录耗尽连接池。
        var pre = policy.requireUnlocked(credentials.hash(caller.credential()), caller.csrfToken(), Set.of(), true, true);
        if (pre.mode() == SessionModeVO.LEARNER) {
            throw new BusinessException("ROLE_FORBIDDEN", "Use the known context teacher-session operation");
        }
        var username = new UsernameVO(request.username());
        var teacherId = limiter.authenticate(username.value() + '\u0000' + sourceIp, now(),
                () -> authentication.authenticate(username, request.password()));
        return transactions.execute(() -> {
            var old = policy.require(credentials.hash(caller.credential()), caller.csrfToken(), Set.of(), true, true);
            if (old.mode() == SessionModeVO.LEARNER) {
                throw new BusinessException("ROLE_FORBIDDEN", "Use the known context teacher-session operation");
            }
            var rotated = policy.rotate(old, teacherId, null);
            return new IdentityResultDTO(view(rotated.session()), null, rotated.credential(), false);
        });
    }

    public void logout(CallerSecurityDTO caller) {
        transactions.execute(() -> {
            var current = policy.require(credentials.hash(caller.credential()), caller.csrfToken(),
                    Set.of(SessionModeVO.TEACHER, SessionModeVO.LEARNER), true, false);
            policy.revoke(current);
            return null;
        });
    }

    public int purgeStaleSessions(Duration retention, int batchSize) {
        return transactions.execute(() -> policy.purgeStaleSessions(retention, batchSize));
    }

    public void seedTeachers(List<TeacherSeedRequestDTO> seeds) {
        transactions.execute(() -> {
            for (var seed : seeds) {
                teacherSeeds.seedTeacher(new TeacherId(seed.id()), new UsernameVO(seed.username()), seed.password());
            }
            return null;
        });
    }

    private Instant now() { return clock.instant().truncatedTo(ChronoUnit.MILLIS); }
    private SessionResponseDTO anonymousView() { return new SessionResponseDTO("ANONYMOUS", null, null, null); }
    private SessionResponseDTO view(BrowserSessionAggregate s) {
        if (s.mode() == SessionModeVO.ANONYMOUS) return anonymousView();
        return new SessionResponseDTO(s.mode().name(), s.teacherId() == null ? null : s.teacherId().value(),
                s.contextId() == null ? null : s.contextId().value(), s.effectiveExpiry());
    }
}
