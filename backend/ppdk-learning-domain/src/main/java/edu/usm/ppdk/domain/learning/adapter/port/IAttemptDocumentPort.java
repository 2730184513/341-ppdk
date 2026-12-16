package edu.usm.ppdk.domain.learning.adapter.port;
import edu.usm.ppdk.domain.learning.model.entity.AttemptEnvelopeEntity;
import edu.usm.ppdk.domain.learning.model.valobj.CanonicalEvidenceVO;
import java.util.Map;
/** JSON实现留Infrastructure；这里仅接受JDK文档值，不暴露库节点或API DTO。 */
public interface IAttemptDocumentPort {
    AttemptEnvelopeEntity decode(Map<String,Object> document);
    CanonicalEvidenceVO canonicalize(AttemptEnvelopeEntity evidence);
    Map<String,Object> document(AttemptEnvelopeEntity evidence);
}
