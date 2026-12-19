package edu.usm.ppdk.types.common;

import java.util.Objects;
import java.util.UUID;

/** 身份会话与学习上下文之间共享的绑定身份。 */
public record ContextId(UUID value) {
    public ContextId {
        Objects.requireNonNull(value, "Context ID is required");
    }
}
