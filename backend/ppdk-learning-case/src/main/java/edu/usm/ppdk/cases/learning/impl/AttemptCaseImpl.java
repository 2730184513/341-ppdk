package edu.usm.ppdk.cases.learning.impl;
import edu.usm.ppdk.api.dto.*;
import edu.usm.ppdk.cases.common.CaseTransactions;
import edu.usm.ppdk.cases.learning.*;
import edu.usm.ppdk.domain.identity.adapter.port.ICredentialPort;
import edu.usm.ppdk.domain.identity.model.aggregate.BrowserSessionAggregate;
import edu.usm.ppdk.domain.identity.model.valobj.*;
import edu.usm.ppdk.domain.identity.service.*;
import edu.usm.ppdk.domain.learning.adapter.port.IAttemptDocumentPort;
import edu.usm.ppdk.domain.learning.model.entity.AttemptEnvelopeEntity;
import edu.usm.ppdk.domain.learning.model.valobj.*;
import edu.usm.ppdk.domain.learning.service.*;
import edu.usm.ppdk.types.common.*;
import edu.usm.ppdk.types.exception.*;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;
import java.time.Clock;
import java.util.*;

/** Authorize against the existing record first. Recover from a race only after the entire transaction exits. */
@Service
@Profile("db")
public final class AttemptCaseImpl implements IAttemptCase {
    private final CaseTransactions transactions;private final ISessionService sessions;private final ICredentialPort credentials;
    private final IIdentityPolicy identity;private final ILearningContextService contexts;private final IAttemptService attempts;private final IAttemptDocumentPort documents;private final Clock clock;
    public AttemptCaseImpl(CaseTransactions transactions,ISessionService sessions,ICredentialPort credentials,IIdentityPolicy identity,ILearningContextService contexts,IAttemptService attempts,IAttemptDocumentPort documents,Clock clock) {
        this.transactions=transactions;this.sessions=sessions;this.credentials=credentials;this.identity=identity;this.contexts=contexts;this.attempts=attempts;this.documents=documents;this.clock=clock;
    }
    public AttemptReceiptResponseDTO receive(CallerSecurityDTO caller,UUID pathId,AttemptDocumentRequestDTO request) {
        var evidence=documents.decode(request.document());
        if(!pathId.equals(evidence.attemptId()))throw new BusinessException("ID_MISMATCH","Path and body attempt identifiers must match");
        var canonical=documents.canonicalize(evidence);
        try {return transactions.execute(()->receive(caller,evidence,canonical,false));}
        catch(OriginalAttemptAppeared raced) {return transactions.execute(()->receive(caller,evidence,canonical,true));}
        catch(StorageFailure failure) {
            if(failure.kind()!=StorageFailure.Kind.CONFLICT || failure.conflictTarget()!=StorageFailure.ConflictTarget.ATTEMPT_ID)throw failure;
            return transactions.execute(()->receive(caller,evidence,canonical,true));
        }
    }
    private AttemptReceiptResponseDTO receive(CallerSecurityDTO caller,AttemptEnvelopeEntity evidence,CanonicalEvidenceVO canonical,boolean existingOnly) {
        var session=sessions.require(credentials.hash(caller.credential()),caller.csrfToken(),Set.of(SessionModeVO.TEACHER,SessionModeVO.LEARNER),true,false);
        var reference=attempts.reference(evidence.attemptId());
        if(reference.isPresent()) {
            var ref=reference.get();requireReference(session,ref.ownerTeacherId(),ref.contextId());
            identity.requireOwnedStudent(ref.ownerTeacherId(),ref.studentId(),true);var context=contexts.load(ref.contextId(),true);
            context.requireUploadAccess(session.principal(clock.instant()));
            var stored=attempts.load(ref.id());var replay=attempts.replay(context,session.principal(clock.instant()),stored,canonical);
            sessions.recordSuccessfulRequest(session);return AttemptViews.receipt(replay,true);
        }
        if(existingOnly)throw new StorageFailure(StorageFailure.Kind.UNAVAILABLE,null);
        var ref=contexts.reference(evidence.contextId()).orElseThrow(()->new BusinessException("RESOURCE_NOT_FOUND","Context was not found"));
        requireReference(session,ref.ownerTeacherId(),ref.id());identity.requireOwnedStudent(ref.ownerTeacherId(),ref.studentId(),true);
        var context=contexts.load(ref.id(),true);
        // A record created while waiting for the parent lock may belong to another student. Do not take a second parent lock out of order.
        if(attempts.reference(evidence.attemptId()).isPresent())throw new OriginalAttemptAppeared();
        var accepted=attempts.accept(context,session.principal(clock.instant()),evidence,canonical);
        sessions.recordSuccessfulRequest(session);return AttemptViews.receipt(accepted,false);
    }
    private void requireReference(BrowserSessionAggregate session,TeacherId owner,ContextId context) {
        if(session.mode()==SessionModeVO.TEACHER && !owner.equals(session.teacherId()) || session.mode()==SessionModeVO.LEARNER && !context.equals(session.contextId()))throw new BusinessException("RESOURCE_NOT_FOUND","Attempt or context was not found");
    }
    private static final class OriginalAttemptAppeared extends RuntimeException { }
}
