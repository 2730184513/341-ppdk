package edu.usm.ppdk.test.unit;

import edu.usm.ppdk.api.dto.CallerSecurityDTO;
import edu.usm.ppdk.api.dto.PrepareContextRequestDTO;
import edu.usm.ppdk.cases.common.CaseTransactions;
import edu.usm.ppdk.cases.learning.impl.LearningContextCaseImpl;
import edu.usm.ppdk.domain.curriculum.model.aggregate.ActivityVersionAggregate;
import edu.usm.ppdk.domain.curriculum.model.entity.SelectItemEntity;
import edu.usm.ppdk.domain.curriculum.model.valobj.ActivityChoiceVO;
import edu.usm.ppdk.domain.curriculum.model.valobj.ActivityKeyVO;
import edu.usm.ppdk.domain.curriculum.model.valobj.ContentResourceVO;
import edu.usm.ppdk.domain.curriculum.model.valobj.ExecutablePlanVO;
import edu.usm.ppdk.domain.curriculum.service.ICurriculumService;
import edu.usm.ppdk.domain.identity.adapter.port.ICredentialPort;
import edu.usm.ppdk.domain.identity.model.aggregate.BrowserSessionAggregate;
import edu.usm.ppdk.domain.identity.model.valobj.AvatarKeyVO;
import edu.usm.ppdk.domain.identity.model.valobj.OwnedStudentSnapshotVO;
import edu.usm.ppdk.domain.identity.model.valobj.RewardKindVO;
import edu.usm.ppdk.domain.identity.model.valobj.SupportSettingsVO;
import edu.usm.ppdk.domain.identity.service.IIdentityPolicy;
import edu.usm.ppdk.domain.identity.service.ISessionService;
import edu.usm.ppdk.domain.learning.adapter.port.ILearningBundlePort;
import edu.usm.ppdk.domain.learning.model.aggregate.LearningContextAggregate;
import edu.usm.ppdk.domain.learning.model.entity.PrepareContextCommandEntity;
import edu.usm.ppdk.domain.learning.model.valobj.ContextReferenceVO;
import edu.usm.ppdk.domain.learning.model.valobj.ContextStatusVO;
import edu.usm.ppdk.domain.learning.model.valobj.LearningBundleVO;
import edu.usm.ppdk.domain.learning.model.valobj.StudentDisplayVO;
import edu.usm.ppdk.domain.learning.service.ILearningContextService;
import edu.usm.ppdk.infrastructure.adapter.port.CredentialPort;
import edu.usm.ppdk.types.common.ContextId;
import edu.usm.ppdk.types.common.StudentId;
import edu.usm.ppdk.types.common.TeacherId;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.TransactionStatus;
import org.springframework.transaction.support.SimpleTransactionStatus;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/** Verifies BE-07: resource verification runs outside FOR UPDATE transaction locks on prepare and activate. */
class LearningContextCaseVerificationOrderTest {
    private final Instant now = Instant.parse("2026-12-01T10:00:00Z");
    private final Clock clock = Clock.fixed(now, ZoneOffset.UTC);
    private final ICredentialPort credentials = new CredentialPort();

    @Test void prepareAndActivateVerifyResourcesBeforeTransactionStarts() {
        var events = new ArrayList<String>();
        var txManager = new PlatformTransactionManager() {
            public TransactionStatus getTransaction(TransactionDefinition definition) {
                events.add("TX_BEGIN");
                return new SimpleTransactionStatus();
            }
            public void commit(TransactionStatus status) { events.add("TX_COMMIT"); }
            public void rollback(TransactionStatus status) { events.add("TX_ROLLBACK"); }
        };
        var sessions = mock(ISessionService.class);
        var identity = mock(IIdentityPolicy.class);
        var curriculum = mock(ICurriculumService.class);
        var contexts = mock(ILearningContextService.class);
        var bundles = mock(ILearningBundlePort.class);

        var teacher = new TeacherId(UUID.randomUUID());
        var student = new StudentId(UUID.randomUUID());
        var contextId = new ContextId(UUID.randomUUID());
        var planId = UUID.randomUUID();
        var revisionId = UUID.randomUUID();
        var deviceId = UUID.randomUUID();
        String hash = "a".repeat(64);
        String opaque = credentials.generate();
        var session = BrowserSessionAggregate.teacher(UUID.randomUUID(), credentials.hash(opaque), teacher, credentials.generate(), now);
        var settings = new SupportSettingsVO(3, false, false, RewardKindVO.STAR);
        var profile = new OwnedStudentSnapshotVO(student, teacher, "Demo", AvatarKeyVO.AVATAR_1, settings, false, 1L);
        var activity = sampleActivity(hash);
        var plan = new ExecutablePlanVO(planId, revisionId, List.of(activity));
        var command = new PrepareContextCommandEntity(contextId, student, revisionId, 1L, deviceId);
        var bundle = new LearningBundleVO(contextId, new StudentDisplayVO(student, "Demo", AvatarKeyVO.AVATAR_1, teacher), settings, revisionId, List.of(activity), hash);
        var prepared = new LearningContextAggregate(command, teacher, planId, "{}", bundle, ContextStatusVO.PREPARED, now, null, null);
        var active = prepared.activate(session.principal(now), profile, plan, hash, false, now);

        when(sessions.requireUnlocked(anyString(), any(), anySet(), anyBoolean(), anyBoolean())).thenReturn(session);
        when(sessions.require(anyString(), any(), anySet(), anyBoolean(), anyBoolean())).thenReturn(session);
        when(identity.requireOwnedStudent(eq(teacher), eq(student), anyBoolean())).thenReturn(profile);
        when(curriculum.requireCurrentExecutablePlan(eq(profile), eq(revisionId), eq(1L))).thenReturn(plan);
        when(contexts.reference(contextId)).thenReturn(Optional.empty());
        when(contexts.create(any(), eq(teacher), eq(profile), eq(plan))).thenReturn(prepared);
        doAnswer(inv -> { events.add("VERIFY_ACTIVITIES"); return null; }).when(bundles).verifyActivities(anyList());
        doAnswer(inv -> { events.add("VERIFY_RESOURCES"); return null; }).when(bundles).verifyResources(any());

        var useCase = new LearningContextCaseImpl(new CaseTransactions(txManager), sessions, credentials, identity, curriculum, contexts, bundles, clock);
        var caller = new CallerSecurityDTO(opaque, session.csrfSecret());

        useCase.prepare(caller, new PrepareContextRequestDTO(contextId.value(), student.value(), revisionId, 1L, deviceId));
        assertEquals(List.of("VERIFY_ACTIVITIES", "TX_BEGIN", "TX_COMMIT"), events);

        events.clear();
        when(contexts.reference(contextId)).thenReturn(Optional.of(new ContextReferenceVO(contextId, teacher, student)));
        when(contexts.load(eq(contextId), anyBoolean())).thenReturn(prepared);
        when(contexts.activate(eq(prepared), any(), eq(profile), eq(plan), eq(hash))).thenReturn(active);

        useCase.activate(caller, contextId.value(), hash);
        assertEquals(List.of("VERIFY_RESOURCES", "TX_BEGIN", "TX_COMMIT"), events);
    }

    private static ActivityVersionAggregate sampleActivity(String hash) {
        var choices = List.of(
                new ActivityChoiceVO("c1", "A", "/content/demo/v1/a.svg", null),
                new ActivityChoiceVO("c2", "B", "/content/demo/v1/b.svg", null),
                new ActivityChoiceVO("c3", "C", "/content/demo/v1/c.svg", null));
        var resources = List.of(
                new ContentResourceVO("/content/demo/v1/q.wav", hash, 10, "audio/wav"),
                new ContentResourceVO("/content/demo/v1/a.svg", hash, 10, "image/svg+xml"),
                new ContentResourceVO("/content/demo/v1/b.svg", hash, 10, "image/svg+xml"),
                new ContentResourceVO("/content/demo/v1/c.svg", hash, 10, "image/svg+xml"));
        return new ActivityVersionAggregate(new ActivityKeyVO("demo", 1), "Demo", "SELECT_ONE", 1, "en",
                List.of(new SelectItemEntity("q1", "Find A.", "/content/demo/v1/q.wav", choices, "c1")), resources, hash);
    }
}
