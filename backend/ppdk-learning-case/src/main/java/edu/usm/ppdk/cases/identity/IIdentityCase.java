package edu.usm.ppdk.cases.identity;

import edu.usm.ppdk.api.dto.*;
import java.time.Duration;

public interface IIdentityCase {
    SessionSecurityDTO inspect(String credential);
    IdentityResultDTO readCsrf(String credential);
    IdentityResultDTO readSession(String credential);
    IdentityResultDTO login(CallerSecurityDTO caller, LoginRequestDTO request, String sourceIp);
    void logout(CallerSecurityDTO caller);
    int purgeStaleSessions(Duration retention, int batchSize);
}
