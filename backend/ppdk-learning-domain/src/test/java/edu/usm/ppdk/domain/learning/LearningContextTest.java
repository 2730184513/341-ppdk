package edu.usm.ppdk.domain.learning;

import edu.usm.ppdk.domain.curriculum.model.aggregate.ActivityVersionAggregate;
import edu.usm.ppdk.domain.curriculum.model.entity.SelectItemEntity;
import edu.usm.ppdk.domain.curriculum.model.valobj.*;
import edu.usm.ppdk.domain.identity.model.valobj.*;
import edu.usm.ppdk.domain.learning.model.aggregate.LearningContextAggregate;
import edu.usm.ppdk.domain.learning.model.entity.PrepareContextCommandEntity;
import edu.usm.ppdk.domain.learning.model.valobj.*;
import edu.usm.ppdk.types.common.*;
import edu.usm.ppdk.types.exception.BusinessException;
import org.junit.jupiter.api.Test;
import java.time.Instant;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

class LearningContextTest {
    final Instant now=Instant.parse("2026-10-16T00:00:00Z");
    final TeacherId owner=new TeacherId(UUID.randomUUID());
    final StudentId student=new StudentId(UUID.randomUUID());
    final ContextId id=new ContextId(UUID.randomUUID());
    final String digest="a".repeat(64);
    final SupportSettingsVO settings=new SupportSettingsVO(2,false,false,RewardKindVO.LEAF);
    final OwnedStudentSnapshotVO profile=new OwnedStudentSnapshotVO(student,owner,"Demo",AvatarKeyVO.AVATAR_1,settings,false,1);
    final UUID revision=UUID.randomUUID(),planId=UUID.randomUUID();
    final PrepareContextCommandEntity command=new PrepareContextCommandEntity(id,student,revision,1,UUID.randomUUID());
    final SessionPrincipalVO teacher=new SessionPrincipalVO(UUID.randomUUID(),SessionModeVO.TEACHER,owner,null,now.plusSeconds(3600));
    final SessionPrincipalVO learner=new SessionPrincipalVO(UUID.randomUUID(),SessionModeVO.LEARNER,null,id,now.plusSeconds(3600));

    @Test void stateTransitionsPreserveEveryFrozenValueAndCannotReopen() {
        var prepared=prepared();var active=prepared.activate(teacher,profile,plan(),digest,false,now.plusSeconds(1));
        assertEquals(ContextStatusVO.PREPARED,prepared.status());assertEquals(ContextStatusVO.ACTIVE,active.status());
        assertSame(prepared.bundle(),active.bundle());assertSame(prepared.preparation(),active.preparation());assertEquals(prepared.canonicalPrepare(),active.canonicalPrepare());
        var closed=active.close(owner,now.plusSeconds(2));assertEquals(ContextStatusVO.CLOSED,closed.status());assertEquals(active.activatedAt(),closed.activatedAt());assertSame(closed,closed.close(owner,now.plusSeconds(3)));
        assertEquals("CONTEXT_CLOSED",assertThrows(BusinessException.class,()->closed.activate(teacher,profile,plan(),digest,false,now.plusSeconds(4))).code());
        var preparedClosed=prepared.close(owner,now.minusSeconds(2));assertEquals(now,preparedClosed.closedAt());assertNull(preparedClosed.activatedAt());
    }
    @Test void firstActivationChecksDigestProfilePlanArchiveAndSingleActive() {
        var p=prepared();
        assertEquals("BUNDLE_MISMATCH",assertThrows(BusinessException.class,()->p.activate(teacher,profile,plan(),"b".repeat(64),false,now)).code());
        assertEquals("CONTEXT_STALE",assertThrows(BusinessException.class,()->p.activate(teacher,edited(false),plan(),digest,false,now)).code());
        assertEquals("CONTEXT_STALE",assertThrows(BusinessException.class,()->p.activate(teacher,profile,null,digest,false,now)).code());
        assertEquals("STUDENT_ARCHIVED",assertThrows(BusinessException.class,()->p.activate(teacher,edited(true),plan(),digest,false,now)).code());
        assertEquals("ACTIVE_CONTEXT_EXISTS",assertThrows(BusinessException.class,()->p.activate(teacher,profile,plan(),digest,true,now)).code());
        assertNull(p.activatedAt());
    }
    @Test void teacherActiveResumeIgnoresNewVersionsButStillRejectsArchive() {
        var active=prepared().activate(teacher,profile,plan(),digest,false,now);
        assertSame(active,active.activate(teacher,edited(false),null,digest,false,now.plusSeconds(10)));
        assertEquals("STUDENT_ARCHIVED",assertThrows(BusinessException.class,()->active.activate(teacher,edited(true),null,digest,false,now)).code());
        assertSame(active,active.activate(learner,edited(true),null,digest,false,now.plusSeconds(100)));
    }
    @Test void closedLearnerIsForbiddenWhileClosedTeacherIsConflict() {
        var closed=prepared().activate(teacher,profile,plan(),digest,false,now).close(owner,now);
        var denied=assertThrows(BusinessException.class,()->closed.requireAccess(learner));assertEquals("CONTEXT_CLOSED",denied.code());assertTrue(denied.accessDenied());
        var conflict=assertThrows(BusinessException.class,()->closed.activate(teacher,profile,plan(),digest,false,now));assertEquals("CONTEXT_CLOSED",conflict.code());assertFalse(conflict.accessDenied());
    }
    @Test void ownerIsHiddenBeforeComparingPreparationAndClosedReplayRemainsOriginal() {
        var closed=prepared().close(owner,now);assertDoesNotThrow(()->closed.requireSamePreparation(owner,"canonical-input"));
        assertEquals("CONTEXT_ID_CONFLICT",assertThrows(BusinessException.class,()->closed.requireSamePreparation(owner,"changed")).code());
        assertEquals("RESOURCE_NOT_FOUND",assertThrows(BusinessException.class,()->closed.requireSamePreparation(new TeacherId(UUID.randomUUID()),"changed")).code());
        var otherLearner=new SessionPrincipalVO(UUID.randomUUID(),SessionModeVO.LEARNER,null,new ContextId(UUID.randomUUID()),now.plusSeconds(10));
        assertEquals("RESOURCE_NOT_FOUND",assertThrows(BusinessException.class,()->closed.requireAccess(otherLearner)).code());
    }
    @Test void frozenCollectionsAreDefensiveAndImpossibleTimelinesFail() {
        var original=prepared();assertThrows(UnsupportedOperationException.class,()->original.bundle().activities().clear());
        assertEquals(3,original.bundle().activities().getFirst().items().getFirst().options().size());assertEquals(2,original.bundle().settings().optionCount());
        assertThrows(IllegalArgumentException.class,()->new LearningContextAggregate(command,owner,planId,"canonical-input",original.bundle(),ContextStatusVO.ACTIVE,now,null,null));
        assertThrows(IllegalArgumentException.class,()->new LearningContextAggregate(command,owner,planId,"canonical-input",original.bundle(),ContextStatusVO.CLOSED,now,now,now.minusSeconds(1)));
    }
    @Test void teacherHelpAndResumeRequireKnownActiveContextOriginalOwnerAndPreserveSnapshot() {
        var active=prepared().activate(teacher,profile,plan(),digest,false,now);
        assertDoesNotThrow(()->active.requireTeacherHelp(learner,owner));
        assertEquals("RESOURCE_NOT_FOUND",assertThrows(BusinessException.class,()->active.requireTeacherHelp(learner,new TeacherId(UUID.randomUUID()))).code());
        assertDoesNotThrow(()->active.requireResume(owner,edited(false)));
        assertEquals("STUDENT_ARCHIVED",assertThrows(BusinessException.class,()->active.requireResume(owner,edited(true))).code());
        assertEquals("CONTEXT_CLOSED",assertThrows(BusinessException.class,()->active.close(owner,now).requireResume(owner,profile)).code());
        assertEquals("CONTEXT_NOT_ACTIVATED",assertThrows(BusinessException.class,()->prepared().requireResume(owner,profile)).code());
        assertEquals("CONTEXT_CLOSED",assertThrows(BusinessException.class,()->active.close(owner,now).requireTeacherHelp(learner,owner)).code());
        assertEquals(ContextStatusVO.ACTIVE,active.status());assertEquals(profile.alias(),active.bundle().student().alias());assertEquals(1,active.preparation().expectedProfileVersion());
    }
    @Test void mergedBundleEnforcesThirtyMiBDeduplicatedResourceLimitAndIdentityConsistency() {
        var a1 = sizedActivity("act-one", "/content/act-one/v1/", 3, 4L * 1024 * 1024);
        var a2 = sizedActivity("act-two", "/content/act-two/v1/", 3, 4L * 1024 * 1024);
        var a3 = sizedActivity("act-three", "/content/act-three/v1/", 3, 4L * 1024 * 1024);
        // 3 activities * 12 MiB = 36 MiB unique resources > 30 MiB -> 422 VALIDATION_FAILED
        var over = assertThrows(BusinessException.class, () -> new LearningBundleVO(id,
                new StudentDisplayVO(student, "Demo", AvatarKeyVO.AVATAR_1, owner), settings, revision, List.of(a1, a2, a3), digest));
        assertEquals("VALIDATION_FAILED", over.code());
        assertTrue(over.fieldErrors().containsKey("activities"));
        // Shared URLs deduplicate: 3 activities sharing the same 12 MiB URLs total 12 MiB <= 30 MiB
        var s1 = sizedActivity("shared-one", "/content/shared/v1/", 3, 4L * 1024 * 1024);
        var s2 = sizedActivity("shared-two", "/content/shared/v1/", 3, 4L * 1024 * 1024);
        var s3 = sizedActivity("shared-three", "/content/shared/v1/", 3, 4L * 1024 * 1024);
        assertDoesNotThrow(() -> new LearningBundleVO(id,
                new StudentDisplayVO(student, "Demo", AvatarKeyVO.AVATAR_1, owner), settings, revision, List.of(s1, s2, s3), digest));
        // Conflicting hash for the same URL across activities -> 422 VALIDATION_FAILED
        var conflict = sizedActivity("shared-bad", "/content/shared/v1/", 1, 1024, "f".repeat(64));
        assertEquals("VALIDATION_FAILED", assertThrows(BusinessException.class, () -> new LearningBundleVO(id,
                new StudentDisplayVO(student, "Demo", AvatarKeyVO.AVATAR_1, owner), settings, revision, List.of(s1, conflict), digest)).code());
    }
    private ActivityVersionAggregate sizedActivity(String actId, String prefix, int extraCount, long extraBytes) {
        return sizedActivity(actId, prefix, extraCount, extraBytes, "0".repeat(64));
    }
    private ActivityVersionAggregate sizedActivity(String actId, String prefix, int extraCount, long extraBytes, String hash) {
        String image = prefix + "a.svg", audio = prefix + "a.wav";
        var choices = List.of(new ActivityChoiceVO("a", "A", image, null), new ActivityChoiceVO("b", "B", image, null), new ActivityChoiceVO("c", "C", image, null));
        var resources = new ArrayList<ContentResourceVO>();
        resources.add(new ContentResourceVO(image, hash, 10, "image/svg+xml"));
        resources.add(new ContentResourceVO(audio, hash, 10, "audio/wav"));
        for (int i = 0; i < extraCount; i++) {
            resources.add(new ContentResourceVO(prefix + "extra-" + i + ".svg", hash, extraBytes, "image/svg+xml"));
        }
        return new ActivityVersionAggregate(new ActivityKeyVO(actId, 1), "Demo " + actId, "SELECT_ONE", 1, "en",
                List.of(new SelectItemEntity("one", "Find.", audio, choices, "a")), resources, hash);
    }
    private OwnedStudentSnapshotVO edited(boolean archived){return new OwnedStudentSnapshotVO(student,owner,"Edited",AvatarKeyVO.AVATAR_2,settings,archived,2);}
    private LearningContextAggregate prepared(){return new LearningContextAggregate(command,owner,planId,"canonical-input",new LearningBundleVO(id,new StudentDisplayVO(student,"Demo",AvatarKeyVO.AVATAR_1,owner),settings,revision,List.of(activity()),digest),ContextStatusVO.PREPARED,now,null,null);}
    private ExecutablePlanVO plan(){return new ExecutablePlanVO(planId,revision,List.of(activity()));}
    private ActivityVersionAggregate activity(){
        String image="/content/demo/v1/a.svg",audio="/content/demo/v1/a.wav",hash="0".repeat(64);
        var choices=List.of(new ActivityChoiceVO("a","A",image,null),new ActivityChoiceVO("b","B",image,null),new ActivityChoiceVO("c","C",image,null));
        return new ActivityVersionAggregate(new ActivityKeyVO("demo",1),"Demo","SELECT_ONE",1,"en",List.of(new SelectItemEntity("one","Find.",audio,choices,"a")),
                List.of(new ContentResourceVO(image,hash,10,"image/svg+xml"),new ContentResourceVO(audio,hash,10,"audio/wav")),hash);
    }
}
