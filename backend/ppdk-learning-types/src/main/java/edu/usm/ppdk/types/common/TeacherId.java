package edu.usm.ppdk.types.common;

import java.util.Objects;
import java.util.UUID;

/** 身份、学习和报告共同使用的拥有者身份。 */
public record TeacherId(UUID value) {
    public TeacherId {
        Objects.requireNonNull(value, "Teacher ID is required");
    }
}
