package edu.usm.ppdk.domain.learning.service;
import edu.usm.ppdk.domain.identity.model.valobj.SessionPrincipalVO;
import edu.usm.ppdk.domain.learning.model.aggregate.*;
import edu.usm.ppdk.domain.learning.model.entity.AttemptEnvelopeEntity;
import edu.usm.ppdk.domain.learning.model.valobj.*;
import java.util.*;
public interface IAttemptService {
    Optional<AttemptReferenceVO> reference(UUID id);
    AttemptAggregate load(UUID id);
    AttemptAggregate accept(LearningContextAggregate context,SessionPrincipalVO principal,AttemptEnvelopeEntity evidence,CanonicalEvidenceVO canonical);
    AttemptAggregate replay(LearningContextAggregate context,SessionPrincipalVO principal,AttemptAggregate stored,CanonicalEvidenceVO canonical);
}
