package edu.usm.ppdk.domain.learning.model.valobj;
import edu.usm.ppdk.domain.curriculum.model.valobj.ContentRules;
import edu.usm.ppdk.domain.identity.model.valobj.AvatarKeyVO;
import edu.usm.ppdk.types.common.StudentId;
import edu.usm.ppdk.types.common.TeacherId;
import java.util.Objects;
public record StudentDisplayVO(StudentId id, String alias, AvatarKeyVO avatarKey, TeacherId ownerTeacherId) {
    public StudentDisplayVO {
        Objects.requireNonNull(id); Objects.requireNonNull(avatarKey); Objects.requireNonNull(ownerTeacherId);
        alias = ContentRules.text(alias, 40, "student.alias");
    }
}
