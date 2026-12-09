package edu.usm.ppdk.domain.identity.service.impl;

import edu.usm.ppdk.domain.identity.adapter.repository.IBrowserSessionRepository;
import edu.usm.ppdk.domain.identity.adapter.port.ICredentialPort;
import edu.usm.ppdk.domain.identity.model.aggregate.BrowserSessionAggregate;
import edu.usm.ppdk.domain.identity.model.valobj.SessionModeVO;
import edu.usm.ppdk.domain.identity.model.valobj.SessionRotationVO;
import edu.usm.ppdk.types.common.ContextId;
import edu.usm.ppdk.types.common.TeacherId;
import edu.usm.ppdk.domain.identity.service.ISessionService;
import edu.usm.ppdk.types.exception.BusinessException;
import java.time.Clock;
import java.util.Optional;
import java.util.Set;

public final class SessionServiceImpl implements ISessionService {
    private final IBrowserSessionRepository sessions;
    private final ICredentialPort credentials;
    private final Clock clock;

    public SessionServiceImpl(IBrowserSessionRepository sessions, ICredentialPort credentials, Clock clock) {
        this.sessions = sessions;
        this.credentials = credentials;
        this.clock = clock;
    }

    public Optional<BrowserSessionAggregate> current(String hash, boolean lock) {
        if (hash == null) return Optional.empty();
        return (lock ? sessions.findByCredentialHashForUpdate(hash) : sessions.findByCredentialHash(hash))
                .filter(s -> s.currentAt(clock.instant()));
    }

    /** Lock the session row in the same business transaction. Do not rely on the filter's initial identity. */
    public BrowserSessionAggregate require(String hash, String csrf, Set<SessionModeVO> roles,
                                             boolean write, boolean login) {
        var session = current(hash, true).orElseThrow(() -> new BusinessException(
                login ? "CSRF_INVALID" : "AUTH_REQUIRED", login ? "Current CSRF token is required" : "Current authentication is required"));
        if (!login && session.mode() == SessionModeVO.ANONYMOUS) {
            throw new BusinessException("AUTH_REQUIRED", "Current authentication is required");
        }
        if (!roles.isEmpty() && !roles.contains(session.mode())) {
            throw new BusinessException("ROLE_FORBIDDEN", "Current role is not allowed");
        }
        if (write && !credentials.constantTimeMatches(csrf, session.csrfSecret())) {
            throw new BusinessException("CSRF_INVALID", "Current CSRF token is required");
        }
        return session;
    }

    /** The case authorizes the original identity. Replace only the selected browser session instead of revoking all sessions for the teacher. */
    public SessionRotationVO rotate(BrowserSessionAggregate lockedSession, TeacherId teacher, ContextId context) {
        var now = clock.instant().truncatedTo(java.time.temporal.ChronoUnit.MILLIS);
        lockedSession.principal(now);
        String opaque = credentials.generate();
        var replacement = BrowserSessionAggregate.teacher(java.util.UUID.randomUUID(), credentials.hash(opaque), teacher, credentials.generate(), now);
        if (context != null) { replacement = replacement.downgrade(context, credentials.generate(), now); }
        sessions.update(lockedSession.revoke(now));
        sessions.insert(replacement);
        return new SessionRotationVO(replacement, opaque);
    }
    public void recordSuccessfulRequest(BrowserSessionAggregate lockedSession) {
        sessions.update(lockedSession.touch(clock.instant().truncatedTo(java.time.temporal.ChronoUnit.MILLIS)));
    }
    public void downgradeToLearner(BrowserSessionAggregate lockedSession, edu.usm.ppdk.types.common.ContextId context) {
        var now = clock.instant().truncatedTo(java.time.temporal.ChronoUnit.MILLIS);
        String csrf = lockedSession.mode() == SessionModeVO.LEARNER ? lockedSession.csrfSecret() : credentials.generate();
        var after = lockedSession.downgrade(context, csrf, now);
        if (after != lockedSession) sessions.update(after);
    }
}
