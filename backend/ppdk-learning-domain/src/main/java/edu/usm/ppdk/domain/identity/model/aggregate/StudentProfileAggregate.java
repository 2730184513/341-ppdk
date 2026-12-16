package edu.usm.ppdk.domain.identity.model.aggregate;

import edu.usm.ppdk.domain.identity.model.valobj.AvatarKeyVO;
import edu.usm.ppdk.domain.identity.model.valobj.StudentPatchVO;
import edu.usm.ppdk.domain.identity.model.valobj.SupportSettingsVO;
import edu.usm.ppdk.types.common.StudentId;
import edu.usm.ppdk.types.common.TeacherId;
import edu.usm.ppdk.types.exception.BusinessException;

import java.text.Normalizer;
import java.time.Instant;
import java.util.Objects;

/** 不可变档案快照；拥有者授权与行锁由服务/Case 协作完成。 */
public record StudentProfileAggregate(StudentId id, TeacherId ownerTeacherId, String alias,
                                      AvatarKeyVO avatarKey, SupportSettingsVO settings,
                                      Instant archivedAt, long version, Instant createdAt, Instant updatedAt) {
    public StudentProfileAggregate {
        Objects.requireNonNull(id, "Student ID is required");
        Objects.requireNonNull(ownerTeacherId, "Owner is required");
        alias = normalizeAlias(alias);
        if (avatarKey == null) {
            throw BusinessException.invalid("avatarKey", "Avatar key is required");
        }
        if (settings == null) {
            throw BusinessException.invalid("settings", "Complete support settings are required");
        }
        Objects.requireNonNull(createdAt, "Creation time is required");
        Objects.requireNonNull(updatedAt, "Update time is required");
        if (version < 1 || updatedAt.isBefore(createdAt)
                || (archivedAt != null && (archivedAt.isBefore(createdAt) || archivedAt.isAfter(updatedAt)))) {
            throw new IllegalArgumentException("Invalid profile version or timeline");
        }
    }

    public static StudentProfileAggregate create(StudentId id, TeacherId owner, String alias,
                                                   AvatarKeyVO avatar, SupportSettingsVO settings, Instant now) {
        return new StudentProfileAggregate(id, owner, alias, avatar, settings, null, 1, now, now);
    }

    /** 种子重放只接受同一定义；首次服务器时间不参与比较，也从不重置。 */
    public boolean sameSeedDefinition(StudentProfileAggregate seed) {
        return seed != null && id.equals(seed.id) && ownerTeacherId.equals(seed.ownerTeacherId)
                && alias.equals(seed.alias) && avatarKey == seed.avatarKey && settings.equals(seed.settings)
                && archived() == seed.archived() && version == seed.version;
    }

    public boolean archived() {
        return archivedAt != null;
    }

    public StudentProfileAggregate edit(long expectedVersion, StudentPatchVO patch, Instant now) {
        Objects.requireNonNull(patch, "Patch is required");
        Objects.requireNonNull(now, "Current time is required");
        // 即使同值或重复归档也先校验版本，避免旧请求被误认为成功。
        if (expectedVersion != version) {
            throw new BusinessException("VERSION_MISMATCH", "Profile version does not match");
        }
        if (archived()) {
            if (patch.alias() != null || patch.avatarKey() != null || patch.settings() != null) {
                throw new BusinessException("STUDENT_ARCHIVED", "Archived profiles cannot be edited");
            }
            return this;
        }
        String nextAlias = patch.alias() == null ? alias : normalizeAlias(patch.alias());
        AvatarKeyVO nextAvatar = patch.avatarKey() == null ? avatarKey : patch.avatarKey();
        SupportSettingsVO nextSettings = patch.settings() == null ? settings : patch.settings();
        boolean archive = Boolean.TRUE.equals(patch.archived());
        if (nextAlias.equals(alias) && nextAvatar == avatarKey && nextSettings.equals(settings) && !archive) {
            return this;
        }
        Instant effectiveNow = now.isBefore(updatedAt) ? updatedAt : now;
        return new StudentProfileAggregate(id, ownerTeacherId, nextAlias, nextAvatar, nextSettings,
                archive ? effectiveNow : null, Math.incrementExact(version), createdAt, effectiveNow);
    }

    private static String normalizeAlias(String alias) {
        if (alias == null) {
            throw BusinessException.invalid("alias", "Alias is required");
        }
        for (int i=0;i<alias.length();i++) {
            char ch=alias.charAt(i);
            if (Character.isHighSurrogate(ch)) {
                if (++i==alias.length() || !Character.isLowSurrogate(alias.charAt(i))) {
                    throw BusinessException.invalid("alias", "Alias must contain valid Unicode text");
                }
            } else if (ch==0 || Character.isLowSurrogate(ch)) {
                throw BusinessException.invalid("alias", "Alias must contain valid Unicode text");
            }
        }
        String normalized = Normalizer.normalize(alias.strip(), Normalizer.Form.NFC);
        int length = normalized.codePointCount(0, normalized.length());
        if (normalized.isBlank() || length < 1 || length > 40) {
            throw BusinessException.invalid("alias", "Alias must contain 1 to 40 Unicode code points");
        }
        return normalized;
    }
}
