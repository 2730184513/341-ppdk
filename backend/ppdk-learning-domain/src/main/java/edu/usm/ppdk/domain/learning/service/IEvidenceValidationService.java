package edu.usm.ppdk.domain.learning.service;
import edu.usm.ppdk.domain.curriculum.model.aggregate.ActivityVersionAggregate;
import edu.usm.ppdk.domain.identity.model.valobj.SupportSettingsVO;
import edu.usm.ppdk.domain.learning.model.entity.AttemptEnvelopeEntity;
import edu.usm.ppdk.domain.learning.model.valobj.ValidatedAttemptVO;
public interface IEvidenceValidationService {
    ValidatedAttemptVO validate(ActivityVersionAggregate activity,SupportSettingsVO settings,AttemptEnvelopeEntity evidence);
}
