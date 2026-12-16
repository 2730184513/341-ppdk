package edu.usm.ppdk.domain.identity.model.entity;

import edu.usm.ppdk.domain.identity.model.valobj.UsernameVO;
import edu.usm.ppdk.types.common.TeacherId;

import java.util.Objects;

/** 密码验证由适配端口承担；实体日志不得包含哈希。 */
public record TeacherAccountEntity(TeacherId id, UsernameVO username, String passwordHash, boolean enabled) {
    public TeacherAccountEntity {
        Objects.requireNonNull(id);
        Objects.requireNonNull(username);
        if (passwordHash == null || passwordHash.isBlank()) {
            throw new IllegalArgumentException("Password hash is required");
        }
    }

    @Override
    public String toString() {
        return "TeacherAccountEntity[id=" + id + ", enabled=" + enabled + "]";
    }
}
