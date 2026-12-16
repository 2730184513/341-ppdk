package edu.usm.ppdk.cases.learning.impl;

import edu.usm.ppdk.api.dto.*;
import edu.usm.ppdk.cases.common.CaseTransactions;
import edu.usm.ppdk.cases.learning.LearningViews;
import edu.usm.ppdk.cases.learning.ILearningContextCase;
import edu.usm.ppdk.domain.curriculum.service.ICurriculumService;
import edu.usm.ppdk.domain.identity.adapter.port.ICredentialPort;
import edu.usm.ppdk.domain.identity.model.aggregate.BrowserSessionAggregate;
import edu.usm.ppdk.domain.identity.model.valobj.*;
import edu.usm.ppdk.domain.identity.service.*;
import edu.usm.ppdk.domain.learning.adapter.port.ILearningBundlePort;
import edu.usm.ppdk.domain.learning.model.aggregate.LearningContextAggregate;
import edu.usm.ppdk.domain.learning.model.entity.PrepareContextCommandEntity;
import edu.usm.ppdk.domain.learning.model.valobj.*;
import edu.usm.ppdk.domain.learning.service.ILearningContextService;
import edu.usm.ppdk.types.common.*;
import edu.usm.ppdk.types.exception.*;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;
import java.time.Clock;
import java.util.Set;
import java.util.UUID;

/** 统一锁序Session→Student→Context；PK竞争仅在完整回滚后重读原记录。 */
@Service
@Profile("db")
public final class LearningContextCaseImpl implements ILearningContextCase {
    private final CaseTransactions transactions;
    private final ISessionService sessions;
    private final ICredentialPort credentials;
    private final IIdentityPolicy identity;
    private final ICurriculumService curriculum;
    private final ILearningContextService contexts;
    private final ILearningBundlePort bundles;
    private final Clock clock;
    public LearningContextCaseImpl(CaseTransactions transactions,ISessionService sessions,ICredentialPort credentials,
                                  IIdentityPolicy identity,ICurriculumService curriculum,ILearningContextService contexts,
                                  ILearningBundlePort bundles,Clock clock) {
        this.transactions=transactions;this.sessions=sessions;this.credentials=credentials;this.identity=identity;
        this.curriculum=curriculum;this.contexts=contexts;this.bundles=bundles;this.clock=clock;
    }
    public PrepareContextResultDTO prepare(CallerSecurityDTO caller,PrepareContextRequestDTO r) {
        var command=new PrepareContextCommandEntity(new ContextId(r.contextId()),new StudentId(r.studentId()),r.planRevisionId(),r.expectedProfileVersion(),r.deviceId());
        // 在获取任何 FOR UPDATE 行锁与事务前无锁预检并完成静态媒体 I/O 与 SHA-256 校验（BE-07）。
        var preSession=requireUnlocked(caller,true);
        if(contexts.reference(command.contextId()).isEmpty()) {
            var preProfile=identity.requireOwnedStudent(preSession.teacherId(),command.studentId(),false);
            if(!preProfile.archived() && preProfile.version()==command.expectedProfileVersion()) {
                var prePlan=curriculum.requireCurrentExecutablePlan(preProfile,command.planRevisionId(),command.expectedProfileVersion());
                bundles.verifyActivities(prePlan.activities());
            }
        }
        try { return transactions.execute(() -> prepareInTransaction(caller,command,false)); }
        catch(StorageFailure failure) {
            if(failure.kind()!=StorageFailure.Kind.CONFLICT || failure.conflictTarget()!=StorageFailure.ConflictTarget.CONTEXT_ID)throw failure;
            return transactions.execute(() -> prepareInTransaction(caller,command,true));
        }
    }
    private PrepareContextResultDTO prepareInTransaction(CallerSecurityDTO caller,PrepareContextCommandEntity command,boolean recovery) {
        var session=require(caller,true,true);var reference=contexts.reference(command.contextId());
        if(reference.isPresent()) {
            requireReference(session,reference.get());
            identity.requireOwnedStudent(session.teacherId(),reference.get().studentId(),true);
            var replay=contexts.replay(contexts.load(command.contextId(),true),session.teacherId(),command);
            sessions.recordSuccessfulRequest(session);return new PrepareContextResultDTO(LearningViews.context(replay),false);
        }
        if(recovery)throw new StorageFailure(StorageFailure.Kind.UNAVAILABLE,null);
        var profile=identity.requireOwnedStudent(session.teacherId(),command.studentId(),true);
        // 同父行等待者拿锁后重查；跨父行竞争由唯一键及外层新事务恢复。
        reference=contexts.reference(command.contextId());
        if(reference.isPresent()) {
            requireReference(session,reference.get());
            // 若新出现的原记录属于另一学生，只读比较后拒绝，不倒序取得第二父锁。
            var replay=contexts.replay(contexts.load(command.contextId(),reference.get().studentId().equals(command.studentId())),session.teacherId(),command);
            sessions.recordSuccessfulRequest(session);return new PrepareContextResultDTO(LearningViews.context(replay),false);
        }
        var plan=curriculum.requireCurrentExecutablePlan(profile,command.planRevisionId(),command.expectedProfileVersion());
        var created=contexts.create(command,session.teacherId(),profile,plan);
        sessions.recordSuccessfulRequest(session);return new PrepareContextResultDTO(LearningViews.context(created),true);
    }
    public ContextInfoResponseDTO read(CallerSecurityDTO caller,UUID id) {
        return transactions.execute(() -> {
            var session=require(caller,false,false);requireReference(session,reference(new ContextId(id)));var context=contexts.load(new ContextId(id),false);
            context.requireAccess(session.principal(clock.instant()));sessions.recordSuccessfulRequest(session);return LearningViews.context(context);
        });
    }
    public LearningBundleResponseDTO bundle(CallerSecurityDTO caller,UUID id) {
        return transactions.execute(() -> {
            var session=require(caller,false,false);requireReference(session,reference(new ContextId(id)));var context=contexts.load(new ContextId(id),false);
            context.requireAccess(session.principal(clock.instant()));var result=LearningViews.bundle(context.bundle());
            sessions.recordSuccessfulRequest(session);return result;
        });
    }
    public ActivationReceiptResponseDTO activate(CallerSecurityDTO caller,UUID id,String digest) {
        // 在获取 FOR UPDATE 行锁事务前完成无锁授权预检与不可变媒体资源 SHA-256 校验（BE-07）。
        var preSession=requireUnlocked(caller,false);
        var preRef=reference(new ContextId(id));
        requireReference(preSession,preRef);
        if(preSession.mode()==SessionModeVO.TEACHER) {
            var preProfile=identity.requireOwnedStudent(preRef.ownerTeacherId(),preRef.studentId(),false);
            var preContext=contexts.load(preRef.id(),false);
            var prePrincipal=preSession.principal(clock.instant());
            preContext.requireActivationAllowed(prePrincipal,preProfile,digest);
            if(preContext.status()==ContextStatusVO.PREPARED) {
                curriculum.requireCurrentExecutablePlan(preProfile,preContext.preparation().planRevisionId(),preContext.preparation().expectedProfileVersion());
            }
            bundles.verifyResources(preContext.bundle());
        }
        try {
            return transactions.execute(() -> {
                var session=require(caller,true,false);var reference=reference(new ContextId(id));requireReference(session,reference);
                var profile=identity.requireOwnedStudent(reference.ownerTeacherId(),reference.studentId(),true);
                var context=contexts.load(reference.id(),true);var principal=session.principal(clock.instant());
                context.requireActivationAllowed(principal,profile,digest);
                var plan=context.status()==ContextStatusVO.PREPARED
                        ? curriculum.requireCurrentExecutablePlan(profile,context.preparation().planRevisionId(),context.preparation().expectedProfileVersion()) : null;
                var after=contexts.activate(context,principal,profile,plan,digest);
                sessions.downgradeToLearner(session,after.id());
                return new ActivationReceiptResponseDTO(id,"LEARNER",after.activatedAt(),context.status()==ContextStatusVO.ACTIVE);
            });
        } catch(StorageFailure failure) {
            if(failure.kind()==StorageFailure.Kind.CONFLICT && failure.conflictTarget()==StorageFailure.ConflictTarget.ACTIVE_CONTEXT)
                throw new BusinessException("ACTIVE_CONTEXT_EXISTS","Another learning context is active for this student");
            throw failure;
        }
    }
    public ContextInfoResponseDTO close(CallerSecurityDTO caller,UUID id) {
        var closed = transactions.execute(() -> {
            var session=require(caller,true,true);var reference=reference(new ContextId(id));requireReference(session,reference);
            identity.requireOwnedStudent(session.teacherId(),reference.studentId(),true);
            var after=contexts.close(contexts.load(reference.id(),true),session.teacherId());
            sessions.recordSuccessfulRequest(session);return after;
        });
        // 主关闭事务提交后再独立事务撤销绑定该 Context 的活跃 LEARNER 会话，避免与 Session→Student→Context 锁序形成环路，且不影响 TEACHER 会话。
        transactions.execute(() -> {
            sessions.revokeActiveLearnerSessions(closed.id());
            return null;
        });
        return LearningViews.context(closed);
    }
    private BrowserSessionAggregate require(CallerSecurityDTO caller,boolean write,boolean teacherOnly) {
        return sessions.require(credentials.hash(caller.credential()),caller.csrfToken(),teacherOnly?Set.of(SessionModeVO.TEACHER):Set.of(SessionModeVO.TEACHER,SessionModeVO.LEARNER),write,false);
    }
    private BrowserSessionAggregate requireUnlocked(CallerSecurityDTO caller,boolean teacherOnly) {
        return sessions.requireUnlocked(credentials.hash(caller.credential()),caller.csrfToken(),teacherOnly?Set.of(SessionModeVO.TEACHER):Set.of(SessionModeVO.TEACHER,SessionModeVO.LEARNER),true,false);
    }
    private ContextReferenceVO reference(ContextId id) {
        return contexts.reference(id).orElseThrow(() -> new BusinessException("RESOURCE_NOT_FOUND","Context was not found"));
    }
    private void requireReference(BrowserSessionAggregate session,ContextReferenceVO ref) {
        if((session.mode()==SessionModeVO.TEACHER && !ref.ownerTeacherId().equals(session.teacherId()))
                || (session.mode()==SessionModeVO.LEARNER && !ref.id().equals(session.contextId())))
            throw new BusinessException("RESOURCE_NOT_FOUND","Context was not found");
    }
}
