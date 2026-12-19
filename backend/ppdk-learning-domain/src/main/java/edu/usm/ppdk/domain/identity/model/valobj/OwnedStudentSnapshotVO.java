package edu.usm.ppdk.domain.identity.model.valobj;

import edu.usm.ppdk.domain.identity.model.aggregate.StudentProfileAggregate;
import edu.usm.ppdk.types.common.StudentId;
import edu.usm.ppdk.types.common.TeacherId;

/** 跨上下文只读身份快照；不携带 edit 或存储能力。 */
public record OwnedStudentSnapshotVO(StudentId id, TeacherId ownerTeacherId, String alias,
                                      AvatarKeyVO avatarKey, SupportSettingsVO settings, boolean archived, long version) {
    public static OwnedStudentSnapshotVO from(StudentProfileAggregate profile) {
        return new OwnedStudentSnapshotVO(profile.id(), profile.ownerTeacherId(), profile.alias(), profile.avatarKey(),
                profile.settings(), profile.archived(), profile.version());
    }
}
