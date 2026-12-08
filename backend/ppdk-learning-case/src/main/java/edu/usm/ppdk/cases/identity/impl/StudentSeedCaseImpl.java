package edu.usm.ppdk.cases.identity.impl;

import edu.usm.ppdk.api.dto.StudentSeedRequestDTO;
import edu.usm.ppdk.cases.common.CaseTransactions;
import edu.usm.ppdk.cases.identity.IStudentSeedCase;
import edu.usm.ppdk.domain.identity.adapter.repository.IStudentSeedRepository;
import edu.usm.ppdk.domain.identity.model.aggregate.StudentProfileAggregate;
import edu.usm.ppdk.domain.identity.model.valobj.*;
import edu.usm.ppdk.types.common.StudentId;
import edu.usm.ppdk.types.common.TeacherId;
import edu.usm.ppdk.types.exception.BusinessException;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;
import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.HashSet;
import java.util.List;

/** Seed one batch in a controlled transaction. For concurrent inserts of the same ID, wait, lock, and compare instead of replacing an existing profile. */
@Service
@Profile("db")
public final class StudentSeedCaseImpl implements IStudentSeedCase {
    private final CaseTransactions transactions;
    private final IStudentSeedRepository profiles;
    private final Clock clock;
    public StudentSeedCaseImpl(CaseTransactions transactions, IStudentSeedRepository profiles, Clock clock) {
        this.transactions=transactions;this.profiles=profiles;this.clock=clock;
    }
    public int seedStudents(List<StudentSeedRequestDTO> students, boolean dryRun) {
        return transactions.execute(() -> {
            if(students==null || students.isEmpty())throw BusinessException.invalid("students","Seed students are required");
            Instant now=clock.instant().truncatedTo(ChronoUnit.MILLIS);
            var decoded=students.stream().map(s -> decode(s,now)).toList();
            var ids=new HashSet<StudentId>();
            for(var profile:decoded) {
                if(!ids.add(profile.id()))throw BusinessException.invalid("students","Seed IDs must be unique");
                if(!profiles.ownerExists(profile.ownerTeacherId()))throw conflict();
            }
            // Use a fixed lock order so concurrent batches cannot lock records in opposite orders.
            for(var profile:decoded.stream().sorted(java.util.Comparator.comparing(p -> p.id().value())).toList()) {
                if(!dryRun)profiles.insertIfAbsent(profile);
                var existing=profiles.findByIdForUpdate(profile.id());
                if(existing.isPresent() && !existing.get().sameSeedDefinition(profile))throw conflict();
                if(!dryRun && existing.isEmpty())throw new IllegalStateException("Seed insert did not produce a profile");
            }
            return decoded.size();
        });
    }
    private StudentProfileAggregate decode(StudentSeedRequestDTO s,Instant now) {
        if(s==null || s.id()==null || s.ownerTeacherId()==null || s.settings()==null || s.version()!=1)
            throw BusinessException.invalid("students","Complete initial-version seed definition is required");
        try {
            var settings=s.settings();
            return new StudentProfileAggregate(new StudentId(s.id()),new TeacherId(s.ownerTeacherId()),s.alias(),
                    AvatarKeyVO.valueOf(s.avatarKey()),new SupportSettingsVO(settings.optionCount(),settings.soundEnabled(),
                    settings.celebrationEnabled(),RewardKindVO.valueOf(settings.rewardKind())),s.archived()?now:null,1,now,now);
        } catch(IllegalArgumentException | NullPointerException invalid) {
            throw BusinessException.invalid("students","Invalid seed profile definition");
        }
    }
    private BusinessException conflict(){return new BusinessException("SEED_CONFLICT","Existing demo data differs from the seed definition");}
}
