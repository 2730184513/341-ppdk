package edu.usm.ppdk.domain.identity.model.valobj;

import edu.usm.ppdk.domain.identity.model.aggregate.StudentProfileAggregate;
import edu.usm.ppdk.types.common.StudentId;
import edu.usm.ppdk.types.common.TeacherId;

/** Read-only identity snapshot shared across contexts. It carries no edit or storage capabilities. */
public record OwnedStudentSnapshotVO(StudentId id, TeacherId ownerTeacherId, String alias,
                                      AvatarKeyVO avatarKey, SupportSettingsVO settings, boolean archived, long version) {
    public static OwnedStudentSnapshotVO from(StudentProfileAggregate profile) {
        return new OwnedStudentSnapshotVO(profile.id(), profile.ownerTeacherId(), profile.alias(), profile.avatarKey(),
                profile.settings(), profile.archived(), profile.version());
    }
}
