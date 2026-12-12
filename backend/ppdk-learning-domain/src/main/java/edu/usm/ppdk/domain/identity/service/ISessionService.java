package edu.usm.ppdk.domain.identity.service;

import edu.usm.ppdk.domain.identity.model.aggregate.BrowserSessionAggregate;
import edu.usm.ppdk.domain.identity.model.valobj.SessionModeVO;
import edu.usm.ppdk.domain.identity.model.valobj.SessionRotationVO;
import edu.usm.ppdk.types.common.ContextId;
import edu.usm.ppdk.types.common.TeacherId;
import java.util.Optional;
import java.util.Set;

public interface ISessionService {
    Optional<BrowserSessionAggregate> current(String hash, boolean lock);
    BrowserSessionAggregate require(String hash, String csrf, Set<SessionModeVO> roles, boolean write, boolean login);
    /** After the case authorizes the original identity and context, rotate only the selected session in that transaction. A null context means teacher mode. */
    SessionRotationVO rotate(BrowserSessionAggregate lockedSession, TeacherId teacher, ContextId context);
    void recordSuccessfulRequest(BrowserSessionAggregate lockedSession);
    void downgradeToLearner(BrowserSessionAggregate lockedSession, edu.usm.ppdk.types.common.ContextId context);
}
