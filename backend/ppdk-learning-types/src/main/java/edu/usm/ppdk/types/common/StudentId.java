package edu.usm.ppdk.types.common;

import java.util.Objects;
import java.util.UUID;

/** 多上下文共用的学生身份，避免与教师身份互换。 */
public record StudentId(UUID value) {
    public StudentId {
        Objects.requireNonNull(value, "Student ID is required");
    }
}
