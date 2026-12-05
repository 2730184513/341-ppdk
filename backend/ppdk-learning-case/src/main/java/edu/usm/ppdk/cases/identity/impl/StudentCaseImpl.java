package edu.usm.ppdk.cases.identity.impl;

import edu.usm.ppdk.api.dto.*;
import edu.usm.ppdk.cases.common.TeacherCaseSupport;
import edu.usm.ppdk.cases.identity.IStudentCase;
import edu.usm.ppdk.domain.identity.model.valobj.*;
import edu.usm.ppdk.domain.identity.service.IIdentityPolicy;
import edu.usm.ppdk.domain.identity.service.IStudentService;
import edu.usm.ppdk.types.common.StudentId;
import edu.usm.ppdk.types.exception.BusinessException;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;
import java.util.UUID;

@Service
@Profile("db")
public final class StudentCaseImpl implements IStudentCase {
    private final TeacherCaseSupport access;
    private final IStudentService students;
    private final IIdentityPolicy policy;
    public StudentCaseImpl(TeacherCaseSupport access, IStudentService students, IIdentityPolicy policy) {
        this.access=access; this.students=students; this.policy=policy;
    }
    public StudentResponseDTO create(CallerSecurityDTO caller, StudentCreateRequestDTO request) {
        return access.execute(caller,true,owner -> {
            AvatarKeyVO avatar; RewardKindVO reward;
            try { avatar=AvatarKeyVO.valueOf(request.avatarKey()); reward=RewardKindVO.valueOf(request.settings().rewardKind()); }
            catch (IllegalArgumentException | NullPointerException bad) { throw BusinessException.invalid("settings", "Invalid avatar or reward kind"); }
            var settings=request.settings();
            return dto(OwnedStudentSnapshotVO.from(students.create(new StudentId(UUID.randomUUID()),owner,request.alias(),avatar,
                    new SupportSettingsVO(settings.optionCount(),settings.soundEnabled(),settings.celebrationEnabled(),reward))));
        });
    }
    public StudentResponseDTO read(CallerSecurityDTO caller, UUID id) {
        return access.execute(caller,false,owner -> dto(policy.requireOwnedStudent(owner,new StudentId(id),false)));
    }
    public StudentResponseDTO update(CallerSecurityDTO caller, UUID id, long expectedVersion, StudentPatchRequestDTO request) {
        return access.execute(caller,true,owner -> {
            AvatarKeyVO avatar=null; SupportSettingsVO settings=null;
            try {
                if(request.avatarKey()!=null)avatar=AvatarKeyVO.valueOf(request.avatarKey());
                if(request.settings()!=null) {
                    var s=request.settings();
                    settings=new SupportSettingsVO(s.optionCount(),s.soundEnabled(),s.celebrationEnabled(),RewardKindVO.valueOf(s.rewardKind()));
                }
            } catch(IllegalArgumentException | NullPointerException bad) {
                throw BusinessException.invalid("$","Invalid avatar or support settings");
            }
            var patch=new StudentPatchVO(request.alias(),avatar,settings,request.archived());
            return dto(OwnedStudentSnapshotVO.from(students.edit(owner,new StudentId(id),expectedVersion,patch)));
        });
    }
    public StudentPageResponseDTO list(CallerSecurityDTO caller, boolean includeArchived, int page, int pageSize) {
        return access.execute(caller,false,owner -> {
            var result=policy.listOwned(owner,includeArchived,page,pageSize);
            return new StudentPageResponseDTO(result.items().stream().map(this::dto).toList(),result.page(),result.pageSize(),result.total());
        });
    }
    private StudentResponseDTO dto(OwnedStudentSnapshotVO p) {
        var s=p.settings();
        return new StudentResponseDTO(p.id().value(),p.ownerTeacherId().value(),p.alias(),p.avatarKey().name(),
                new SupportSettingsDTO(s.optionCount(),s.soundEnabled(),s.celebrationEnabled(),s.rewardKind().name()),p.archived(),p.version());
    }
}
