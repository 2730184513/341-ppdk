package edu.usm.ppdk.domain.identity.model.aggregate;

import edu.usm.ppdk.domain.identity.model.valobj.AvatarKeyVO;
import edu.usm.ppdk.domain.identity.model.valobj.StudentPatchVO;
import edu.usm.ppdk.domain.identity.model.valobj.SupportSettingsVO;
import edu.usm.ppdk.types.common.StudentId;
import edu.usm.ppdk.types.common.TeacherId;
import edu.usm.ppdk.types.exception.BusinessException;

import java.time.Instant;
import java.util.Objects;

/** Immutable student profile snapshot. The service and case coordinate owner authorization and row locking. */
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

    /** A repeated seed must match the original definition. Ignore the first server timestamp during comparison and never reset it. */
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
        // Check the version first, even for unchanged fields or repeated archive requests, so a stale request cannot appear successful.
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
        return new StudentProfileAggregate(id, ownerTeacherId, nextAlias, nextAvatar, nextSettings,
                archive ? now : null, Math.incrementExact(version), createdAt, now);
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
        String normalized = alias.trim();
        int length = normalized.codePointCount(0, normalized.length());
        if (length < 1 || length > 40) {
            throw BusinessException.invalid("alias", "Alias must contain 1 to 40 Unicode code points");
        }
        return normalized;
    }
}
