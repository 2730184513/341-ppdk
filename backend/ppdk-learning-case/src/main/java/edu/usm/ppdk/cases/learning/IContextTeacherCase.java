package edu.usm.ppdk.cases.learning;

import edu.usm.ppdk.api.dto.CallerSecurityDTO;
import edu.usm.ppdk.api.dto.IdentityResultDTO;
import edu.usm.ppdk.api.dto.LoginRequestDTO;
import java.util.UUID;

public interface IContextTeacherCase {
    /** Verify the original teacher for the current learner's known active context, then rotate only this browser session. */
    IdentityResultDTO teacherSession(CallerSecurityDTO caller, UUID contextId, LoginRequestDTO request, String sourceIp);
    /** Resume the same active context as its original teacher. Keep the existing snapshot and reject archived contexts. */
    IdentityResultDTO resume(CallerSecurityDTO caller, UUID contextId);
}
