package edu.usm.ppdk.cases.identity.impl;

import edu.usm.ppdk.api.dto.*;
import edu.usm.ppdk.cases.identity.IIdentityCase;
import edu.usm.ppdk.cases.identity.IIdentitySeedCase;
import edu.usm.ppdk.domain.identity.adapter.port.ICredentialPort;
import edu.usm.ppdk.domain.identity.adapter.port.IPasswordPort;
import edu.usm.ppdk.domain.identity.adapter.repository.IBrowserSessionRepository;
import edu.usm.ppdk.domain.identity.adapter.repository.ITeacherAccountRepository;
import edu.usm.ppdk.domain.identity.model.aggregate.BrowserSessionAggregate;
import edu.usm.ppdk.domain.identity.model.entity.TeacherAccountEntity;
import edu.usm.ppdk.domain.identity.model.valobj.SessionModeVO;
import edu.usm.ppdk.domain.identity.model.valobj.UsernameVO;
import edu.usm.ppdk.domain.identity.service.IAuthenticationService;
import edu.usm.ppdk.domain.identity.service.ISessionService;
import edu.usm.ppdk.domain.identity.service.impl.LoginAttemptLimiter;
import edu.usm.ppdk.types.common.TeacherId;
import edu.usm.ppdk.types.exception.BusinessException;
import edu.usm.ppdk.types.exception.StorageFailure;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.TransactionException;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Supplier;

@Service
@Profile("db")
public class IdentityCaseImpl implements IIdentityCase, IIdentitySeedCase {
    private final IBrowserSessionRepository sessions;
    private final ITeacherAccountRepository teachers;
    private final ICredentialPort credentials;
    private final IPasswordPort passwords;
    private final ISessionService policy;
    private final IAuthenticationService authentication;
    private final LoginAttemptLimiter limiter;
    private final Clock clock;
    private final TransactionTemplate transaction;

    public IdentityCaseImpl(IBrowserSessionRepository sessions, ITeacherAccountRepository teachers,
                            ICredentialPort credentials, IPasswordPort passwords,
                            ISessionService policy, IAuthenticationService authentication,
                            LoginAttemptLimiter limiter, Clock clock, PlatformTransactionManager manager) {
        this.sessions = sessions; this.teachers = teachers; this.credentials = credentials; this.passwords = passwords;
        this.policy = policy; this.authentication = authentication; this.limiter = limiter; this.clock = clock;
        transaction = new TransactionTemplate(manager);
        transaction.setIsolationLevel(TransactionDefinition.ISOLATION_READ_COMMITTED);
        transaction.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    public SessionSecurityDTO inspect(String credential) {
        return policy.current(credentials.hash(credential), false)
                .map(s -> new SessionSecurityDTO(view(s), s.csrfSecret()))
                .orElse(new SessionSecurityDTO(anonymousView(), null));
    }

    public IdentityResultDTO readCsrf(String credential) {
        return tx(() -> {
            var existing = policy.current(credentials.hash(credential), true);
            if (existing.isPresent()) {
                var session = existing.get().touch(now());
                sessions.update(session);
                return new IdentityResultDTO(view(session), session.csrfSecret(), null, false);
            }
            String opaque = credentials.generate();
            var session = BrowserSessionAggregate.anonymous(UUID.randomUUID(), credentials.hash(opaque), credentials.generate(), now());
            sessions.insert(session);
            return new IdentityResultDTO(anonymousView(), session.csrfSecret(), opaque, false);
        });
    }

    public IdentityResultDTO readSession(String credential) {
        return tx(() -> {
            var existing = policy.current(credentials.hash(credential), true);
            if (existing.isEmpty()) return new IdentityResultDTO(anonymousView(), null, null, credential != null);
            var session = existing.get().touch(now());
            sessions.update(session);
            return new IdentityResultDTO(view(session), null, null, false);
        });
    }

    public IdentityResultDTO login(CallerSecurityDTO caller, LoginRequestDTO request, String sourceIp) {
        return tx(() -> {
            var old = policy.require(credentials.hash(caller.credential()), caller.csrfToken(), Set.of(), true, true);
            if (old.mode() == SessionModeVO.LEARNER) {
                throw new BusinessException("ROLE_FORBIDDEN", "Use the known context teacher-session operation");
            }
            var username = new UsernameVO(request.username());
            var teacherId = limiter.authenticate(username.value() + '\u0000' + sourceIp, now(),
                    () -> authentication.authenticate(username, request.password()));
            Instant now = now();
            String opaque = credentials.generate();
            var replacement = BrowserSessionAggregate.teacher(UUID.randomUUID(), credentials.hash(opaque), teacherId, credentials.generate(), now);
            sessions.update(old.revoke(now));
            sessions.insert(replacement);
            return new IdentityResultDTO(view(replacement), null, opaque, false);
        });
    }

    public void logout(CallerSecurityDTO caller) {
        tx(() -> {
            var current = policy.require(credentials.hash(caller.credential()), caller.csrfToken(),
                    Set.of(SessionModeVO.TEACHER, SessionModeVO.LEARNER), true, false);
            sessions.update(current.revoke(now()));
            return null;
        });
    }

    public void seedTeachers(List<TeacherSeedRequestDTO> seeds) {
        tx(() -> {
            for (var seed : seeds) {
                var username = new UsernameVO(seed.username());
                var existing = teachers.findByUsername(username);
                if (existing.isPresent()) {
                    var account = existing.get();
                    if (!account.id().value().equals(seed.id()) || !account.enabled() || !passwords.matches(seed.password(), account.passwordHash())) {
                        throw new IllegalStateException("Existing seed account does not match configured seed inputs");
                    }
                } else {
                    teachers.insertSeed(new TeacherAccountEntity(new TeacherId(seed.id()), username, passwords.encodeSeed(seed.password()), true), now());
                }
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

    private <T> T tx(Supplier<T> action) {
        for (int attempt = 0; ; attempt++) {
            try {
                return transaction.execute(status -> action.get());
            } catch (StorageFailure failure) {
                if (failure.kind() != StorageFailure.Kind.RETRYABLE || attempt >= 2) throw failure;
                try { Thread.sleep(ThreadLocalRandom.current().nextLong(10, 31)); }
                catch (InterruptedException interrupted) {
                    Thread.currentThread().interrupt();
                    throw new StorageFailure(StorageFailure.Kind.RETRYABLE, interrupted);
                }
            } catch (TransactionException failure) {
                // Keep framework errors out of responses and avoid retrying when the commit outcome is unknown.
                throw new StorageFailure(StorageFailure.Kind.UNAVAILABLE, failure);
            }
        }
    }
}
