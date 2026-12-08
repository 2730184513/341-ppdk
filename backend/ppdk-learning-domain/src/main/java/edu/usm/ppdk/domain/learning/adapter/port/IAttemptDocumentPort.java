package edu.usm.ppdk.domain.learning.adapter.port;
import edu.usm.ppdk.domain.learning.model.entity.AttemptEnvelopeEntity;
import edu.usm.ppdk.domain.learning.model.valobj.CanonicalEvidenceVO;
import java.util.Map;
/** Implement JSON handling in Infrastructure. Accept only JDK document values here and keep library-specific nodes and API DTOs out. */
public interface IAttemptDocumentPort {
    AttemptEnvelopeEntity decode(Map<String,Object> document);
    CanonicalEvidenceVO canonicalize(AttemptEnvelopeEntity evidence);
    Map<String,Object> document(AttemptEnvelopeEntity evidence);
}
