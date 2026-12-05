package edu.usm.ppdk.domain.learning.service.impl;
import edu.usm.ppdk.domain.identity.model.valobj.SessionPrincipalVO;
import edu.usm.ppdk.domain.learning.adapter.repository.IAttemptRepository;
import edu.usm.ppdk.domain.learning.model.aggregate.*;
import edu.usm.ppdk.domain.learning.model.entity.AttemptEnvelopeEntity;
import edu.usm.ppdk.domain.learning.model.valobj.*;
import edu.usm.ppdk.domain.learning.service.*;
import edu.usm.ppdk.types.exception.BusinessException;
import java.time.Clock;
import java.time.temporal.ChronoUnit;
import java.util.*;
public final class AttemptServiceImpl implements IAttemptService {
    private final IAttemptRepository attempts;private final IEvidenceValidationService validation;private final Clock clock;
    public AttemptServiceImpl(IAttemptRepository attempts,IEvidenceValidationService validation,Clock clock) {this.attempts=attempts;this.validation=validation;this.clock=clock;}
    public Optional<AttemptReferenceVO> reference(UUID id) {return attempts.reference(id);}
    public AttemptAggregate load(UUID id) {return attempts.find(id).orElseThrow(()->new BusinessException("RESOURCE_NOT_FOUND","Attempt was not found"));}
    public AttemptAggregate accept(LearningContextAggregate context,SessionPrincipalVO principal,AttemptEnvelopeEntity evidence,CanonicalEvidenceVO canonical) {
        context.requireUploadAccess(principal);var activity=context.requireUploadActivity(evidence);
        var result=validation.validate(activity,context.bundle().settings(),evidence);
        var attempt=new AttemptAggregate(context.ownerTeacherId(),context.preparation().studentId(),result,canonical,clock.instant().truncatedTo(ChronoUnit.MILLIS));
        attempts.insert(attempt);return attempt;
    }
    public AttemptAggregate replay(LearningContextAggregate context,SessionPrincipalVO principal,AttemptAggregate stored,CanonicalEvidenceVO canonical) {
        context.requireUploadAccess(principal);
        if(!context.id().equals(stored.contextId()) || !context.ownerTeacherId().equals(stored.ownerTeacherId()) || !context.preparation().studentId().equals(stored.studentId()))throw new IllegalStateException("Stored attempt context identity mismatch");
        stored.requireSameContent(canonical);return stored;
    }
}
