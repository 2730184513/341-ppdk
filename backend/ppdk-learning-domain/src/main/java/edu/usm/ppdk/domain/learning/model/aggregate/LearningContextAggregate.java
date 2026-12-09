package edu.usm.ppdk.domain.learning.model.aggregate;

import edu.usm.ppdk.domain.curriculum.model.valobj.ExecutablePlanVO;
import edu.usm.ppdk.domain.identity.model.valobj.OwnedStudentSnapshotVO;
import edu.usm.ppdk.domain.identity.model.valobj.SessionModeVO;
import edu.usm.ppdk.domain.identity.model.valobj.SessionPrincipalVO;
import edu.usm.ppdk.domain.learning.model.entity.PrepareContextCommandEntity;
import edu.usm.ppdk.domain.learning.model.valobj.*;
import edu.usm.ppdk.types.common.ContextId;
import edu.usm.ppdk.types.common.TeacherId;
import edu.usm.ppdk.types.exception.BusinessException;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/** The status may change. The original preparation and bundle remain immutable. Methods return new values and do not start transactions. */
public record LearningContextAggregate(PrepareContextCommandEntity preparation, TeacherId ownerTeacherId, UUID planId,
                                       String canonicalPrepare, LearningBundleVO bundle, ContextStatusVO status,
                                       Instant createdAt, Instant activatedAt, Instant closedAt) {
    public LearningContextAggregate {
        Objects.requireNonNull(preparation); Objects.requireNonNull(ownerTeacherId); Objects.requireNonNull(planId);
        Objects.requireNonNull(bundle); Objects.requireNonNull(status); Objects.requireNonNull(createdAt);
        if (canonicalPrepare == null || canonicalPrepare.isBlank() || !bundle.contextId().equals(preparation.contextId())
                || !bundle.student().id().equals(preparation.studentId()) || !bundle.student().ownerTeacherId().equals(ownerTeacherId)
                || !bundle.planRevisionId().equals(preparation.planRevisionId())) throw new IllegalArgumentException("Context snapshot identity mismatch");
        if ((status == ContextStatusVO.PREPARED && (activatedAt != null || closedAt != null))
                || (status == ContextStatusVO.ACTIVE && (activatedAt == null || closedAt != null))
                || (status == ContextStatusVO.CLOSED && closedAt == null)
                || (activatedAt != null && activatedAt.isBefore(createdAt))
                || (closedAt != null && closedAt.isBefore(activatedAt == null ? createdAt : activatedAt))) {
            throw new IllegalArgumentException("Invalid context state or timeline");
        }
    }
    public ContextId id() { return preparation.contextId(); }
    public void requireOwner(TeacherId teacher) {
        if (!ownerTeacherId.equals(teacher)) throw new BusinessException("RESOURCE_NOT_FOUND", "Context was not found");
    }
    public void requireAccess(SessionPrincipalVO principal) {
        if (principal.mode() == SessionModeVO.TEACHER) { requireOwner(principal.teacherId()); return; }
        if (principal.mode() != SessionModeVO.LEARNER || !id().equals(principal.contextId())) {
            throw new BusinessException("RESOURCE_NOT_FOUND", "Context was not found");
        }
        if (status == ContextStatusVO.CLOSED) throw BusinessException.accessDenied("CONTEXT_CLOSED", "Context is closed");
        if (status != ContextStatusVO.ACTIVE) throw BusinessException.accessDenied("CONTEXT_NOT_ACTIVATED", "Context is not active");
    }
    public void requireSamePreparation(TeacherId teacher, String canonical) {
        requireOwner(teacher);
        if (!canonicalPrepare.equals(canonical)) throw new BusinessException("CONTEXT_ID_CONFLICT", "Context ID is bound to another preparation input");
    }
    public void requireUploadAccess(SessionPrincipalVO principal) {
        requireAccess(principal);
        if(activatedAt==null)throw BusinessException.accessDenied("CONTEXT_NOT_ACTIVATED","Context has never activated");
    }
    public edu.usm.ppdk.domain.curriculum.model.aggregate.ActivityVersionAggregate requireUploadActivity(edu.usm.ppdk.domain.learning.model.entity.AttemptEnvelopeEntity evidence) {
        if(!id().equals(evidence.contextId()) || !preparation.deviceId().equals(evidence.deviceId()))throw new BusinessException("EVIDENCE_CONTEXT_MISMATCH","Evidence context or device does not match the frozen handoff");
        return bundle.activities().stream().filter(a->a.key().equals(evidence.activity())).findFirst()
                .orElseThrow(()->new BusinessException("EVIDENCE_CONTEXT_MISMATCH","Activity version does not belong to the frozen bundle"));
    }
    public LearningContextAggregate activate(SessionPrincipalVO principal, OwnedStudentSnapshotVO profile,
                                               ExecutablePlanVO currentPlan, String digest, boolean otherActive, Instant now) {
        requireActivationAllowed(principal, profile, digest);
        if (principal.mode() == SessionModeVO.LEARNER || status == ContextStatusVO.ACTIVE) return this;
        if (profile.version() != preparation.expectedProfileVersion() || currentPlan == null
                || !currentPlan.revisionId().equals(preparation.planRevisionId()) || !currentPlan.planId().equals(planId)) {
            throw new BusinessException("CONTEXT_STALE", "Current profile or plan changed after preparation");
        }
        if (otherActive) throw new BusinessException("ACTIVE_CONTEXT_EXISTS", "Another learning context is active for this student");
        return new LearningContextAggregate(preparation, ownerTeacherId, planId, canonicalPrepare, bundle, ContextStatusVO.ACTIVE,
                createdAt, now.isBefore(createdAt) ? createdAt : now, null);
    }
    public void requireActivationAllowed(SessionPrincipalVO principal, OwnedStudentSnapshotVO profile, String digest) {
        requireAccess(principal);
        if (status == ContextStatusVO.CLOSED) throw new BusinessException("CONTEXT_CLOSED", "Closed context cannot activate");
        if (!bundle.bundleDigest().equals(digest)) throw new BusinessException("BUNDLE_MISMATCH", "Bundle digest does not match the frozen context");
        if (principal.mode() == SessionModeVO.LEARNER) return;
        if (profile.archived()) throw new BusinessException("STUDENT_ARCHIVED", "Archived students cannot activate learning");
        if (!profile.id().equals(preparation.studentId()) || !profile.ownerTeacherId().equals(ownerTeacherId)) throw new IllegalArgumentException("Wrong locked student");
    }
    /** For adult help in a known context, verify the original teacher before revoking the learner session. */
    public void requireTeacherHelp(SessionPrincipalVO learner, TeacherId teacher) {
        requireAccess(learner);
        if (learner.mode() != SessionModeVO.LEARNER) {
            throw new BusinessException("ROLE_FORBIDDEN", "A learner session is required");
        }
        requireOwner(teacher);
    }
    public void requireResume(TeacherId teacher, OwnedStudentSnapshotVO profile) {
        requireOwner(teacher);
        if (status == ContextStatusVO.CLOSED) { throw new BusinessException("CONTEXT_CLOSED", "Closed context cannot resume"); }
        if (status != ContextStatusVO.ACTIVE) { throw BusinessException.accessDenied("CONTEXT_NOT_ACTIVATED", "Context is not active"); }
        if (!profile.id().equals(preparation.studentId()) || !profile.ownerTeacherId().equals(ownerTeacherId)) {
            throw new IllegalArgumentException("Wrong locked student");
        }
        if (profile.archived()) { throw new BusinessException("STUDENT_ARCHIVED", "Archived students cannot resume learning"); }
    }
    public LearningContextAggregate close(TeacherId teacher, Instant now) {
        requireOwner(teacher);
        if (status == ContextStatusVO.CLOSED) return this;
        Instant earliest = activatedAt == null ? createdAt : activatedAt;
        return new LearningContextAggregate(preparation, ownerTeacherId, planId, canonicalPrepare, bundle, ContextStatusVO.CLOSED,
                createdAt, activatedAt, now.isBefore(earliest) ? earliest : now);
    }
}
