package edu.usm.ppdk.domain.identity.service;

import edu.usm.ppdk.domain.identity.model.aggregate.BrowserSessionAggregate;
import edu.usm.ppdk.domain.identity.model.valobj.SessionModeVO;
import edu.usm.ppdk.domain.identity.model.valobj.SessionRotationVO;
import edu.usm.ppdk.types.common.ContextId;
import edu.usm.ppdk.types.common.TeacherId;
import java.time.Duration;
import java.util.Optional;
import java.util.Set;

public interface ISessionService {
    Optional<BrowserSessionAggregate> current(String hash, boolean lock);
    BrowserSessionAggregate require(String hash, String csrf, Set<SessionModeVO> roles, boolean write, boolean login);
    /** 仅用于认证前置校验（如 login / teacher-session 的 BCrypt 之前），不获取 FOR UPDATE 行锁。 */
    BrowserSessionAggregate requireUnlocked(String hash, String csrf, Set<SessionModeVO> roles, boolean checkCsrf, boolean login);
    /** 创建并持久化匿名 CSRF 会话，返回新会话及明文凭据。 */
    SessionRotationVO createAnonymous();
    /** 撤销当前已锁定会话。 */
    void revoke(BrowserSessionAggregate lockedSession);
    /** Case完成原身份/Context授权后，在其同一事务中仅轮换指定会话；context=null表示教师。 */
    SessionRotationVO rotate(BrowserSessionAggregate lockedSession, TeacherId teacher, ContextId context);
    void recordSuccessfulRequest(BrowserSessionAggregate session);
    void downgradeToLearner(BrowserSessionAggregate lockedSession, edu.usm.ppdk.types.common.ContextId context);
    void revokeActiveLearnerSessions(ContextId contextId);
    /** 按有界批次清理已过期或已撤销超过保留期的历史会话行，不触碰活跃会话。 */
    int purgeStaleSessions(Duration retention, int batchSize);
}
