package edu.usm.ppdk.cases.learning;

import edu.usm.ppdk.api.dto.CallerSecurityDTO;
import edu.usm.ppdk.api.dto.IdentityResultDTO;
import edu.usm.ppdk.api.dto.LoginRequestDTO;
import java.util.UUID;

public interface IContextTeacherCase {
    /** 当前LEARNER的已知ACTIVE Context先验证原教师，再仅轮换本浏览器身份。 */
    IdentityResultDTO teacherSession(CallerSecurityDTO caller, UUID contextId, LoginRequestDTO request, String sourceIp);
    /** 原教师恢复同一ACTIVE Context；不重建快照，归档仍不可恢复。 */
    IdentityResultDTO resume(CallerSecurityDTO caller, UUID contextId);
}
