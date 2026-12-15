package edu.usm.ppdk.cases.learning.impl;

import edu.usm.ppdk.api.dto.CallerSecurityDTO;
import edu.usm.ppdk.api.dto.IdentityResultDTO;
import edu.usm.ppdk.api.dto.LoginRequestDTO;
import edu.usm.ppdk.api.dto.SessionResponseDTO;
import edu.usm.ppdk.cases.common.CaseTransactions;
import edu.usm.ppdk.cases.learning.IContextTeacherCase;
import edu.usm.ppdk.domain.identity.adapter.port.ICredentialPort;
import edu.usm.ppdk.domain.identity.model.aggregate.BrowserSessionAggregate;
import edu.usm.ppdk.domain.identity.model.valobj.SessionModeVO;
import edu.usm.ppdk.domain.identity.model.valobj.UsernameVO;
import edu.usm.ppdk.domain.identity.service.IAuthenticationService;
import edu.usm.ppdk.domain.identity.service.IIdentityPolicy;
import edu.usm.ppdk.domain.identity.service.ISessionService;
import edu.usm.ppdk.domain.identity.service.impl.LoginAttemptLimiter;
import edu.usm.ppdk.domain.learning.model.valobj.ContextReferenceVO;
import edu.usm.ppdk.domain.learning.service.ILearningContextService;
import edu.usm.ppdk.types.common.ContextId;
import edu.usm.ppdk.types.common.TeacherId;
import edu.usm.ppdk.types.exception.BusinessException;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;
import java.time.Clock;
import java.util.Set;
import java.util.UUID;

/** Lock session, student, then context. Do not change stored session state before authorization succeeds. */
@Service
@Profile("db")
public final class ContextTeacherCaseImpl implements IContextTeacherCase {
    private final CaseTransactions transactions;
    private final ISessionService sessions;
    private final ICredentialPort credentials;
    private final IAuthenticationService authentication;
    private final LoginAttemptLimiter limiter;
    private final IIdentityPolicy identity;
    private final ILearningContextService contexts;
    private final Clock clock;

    public ContextTeacherCaseImpl(CaseTransactions transactions, ISessionService sessions,
                                  ICredentialPort credentials,
                                  IAuthenticationService authentication, LoginAttemptLimiter limiter,
                                  IIdentityPolicy identity, ILearningContextService contexts, Clock clock) {
        this.transactions = transactions; this.sessions = sessions;
        this.credentials = credentials; this.authentication = authentication; this.limiter = limiter;
        this.identity = identity; this.contexts = contexts; this.clock = clock;
    }
    @Override
    public IdentityResultDTO teacherSession(CallerSecurityDTO caller, UUID id, LoginRequestDTO request, String sourceIp) {
        return transactions.execute(() -> {
            var old = require(caller, SessionModeVO.LEARNER);
            var reference = reference(id);
            if (!reference.id().equals(old.contextId())) { throw notFound(); }
            var username = new UsernameVO(request.username());
            var teacher = limiter.authenticate(username.value() + '\u0000' + sourceIp, clock.instant(),
                    () -> authentication.authenticate(username, request.password()));
            if (!reference.ownerTeacherId().equals(teacher)) { throw notFound(); }
            identity.requireOwnedStudent(teacher, reference.studentId(), true);
            var context = contexts.load(reference.id(), true);
            context.requireTeacherHelp(old.principal(clock.instant()), teacher);
            return rotate(old, teacher, null);
        });
    }
    @Override
    public IdentityResultDTO resume(CallerSecurityDTO caller, UUID id) {
        return transactions.execute(() -> {
            var old = require(caller, SessionModeVO.TEACHER);
            var reference = reference(id);
            if (!reference.ownerTeacherId().equals(old.teacherId())) { throw notFound(); }
            var profile = identity.requireOwnedStudent(old.teacherId(), reference.studentId(), true);
            var context = contexts.load(reference.id(), true);
            context.requireResume(old.teacherId(), profile);
            return rotate(old, old.teacherId(), context.id());
        });
    }
    private BrowserSessionAggregate require(CallerSecurityDTO caller, SessionModeVO mode) {
        return sessions.require(credentials.hash(caller.credential()), caller.csrfToken(), Set.of(mode), true, false);
    }
    private ContextReferenceVO reference(UUID id) {
        return contexts.reference(new ContextId(id)).orElseThrow(ContextTeacherCaseImpl::notFound);
    }
    private static BusinessException notFound() {
        return new BusinessException("RESOURCE_NOT_FOUND", "Context was not found");
    }
    private IdentityResultDTO rotate(BrowserSessionAggregate old, TeacherId teacher, ContextId context) {
        var result = sessions.rotate(old, teacher, context);
        var replacement = result.session();
        var view = new SessionResponseDTO(replacement.mode().name(),
                replacement.teacherId() == null ? null : replacement.teacherId().value(),
                replacement.contextId() == null ? null : replacement.contextId().value(), replacement.effectiveExpiry());
        return new IdentityResultDTO(view, null, result.credential(), false);
    }
}
