package edu.usm.ppdk.domain.identity.model.valobj;

import edu.usm.ppdk.types.common.ContextId;
import edu.usm.ppdk.types.common.TeacherId;

import java.time.Instant;
import java.util.UUID;

/** 仅由当前有效会话生成，不携带凭据哈希或 CSRF 材料。 */
public record SessionPrincipalVO(UUID sessionId, SessionModeVO mode, TeacherId teacherId,
                                 ContextId contextId, Instant effectiveExpiry) {
}
