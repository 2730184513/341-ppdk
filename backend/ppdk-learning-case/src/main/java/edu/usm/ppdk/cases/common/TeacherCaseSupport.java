package edu.usm.ppdk.cases.common;

import edu.usm.ppdk.api.dto.CallerSecurityDTO;
import edu.usm.ppdk.domain.identity.adapter.port.ICredentialPort;
import edu.usm.ppdk.domain.identity.model.valobj.SessionModeVO;
import edu.usm.ppdk.domain.identity.service.ISessionService;
import edu.usm.ppdk.types.common.TeacherId;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;
import java.util.Set;
import java.util.function.Function;

@Component
@Profile("db")
public final class TeacherCaseSupport {
    private final CaseTransactions transactions;
    private final ISessionService sessions;
    private final ICredentialPort credentials;
    public TeacherCaseSupport(CaseTransactions transactions, ISessionService sessions, ICredentialPort credentials) {
        this.transactions = transactions; this.sessions = sessions; this.credentials = credentials;
    }
    public <T> T execute(CallerSecurityDTO caller, boolean write, Function<TeacherId,T> action) {
        return transactions.execute(() -> {
            var session = sessions.require(credentials.hash(caller.credential()), caller.csrfToken(), Set.of(SessionModeVO.TEACHER), write, false);
            T result = action.apply(session.teacherId());
            sessions.recordSuccessfulRequest(session);
            return result;
        });
    }
}
