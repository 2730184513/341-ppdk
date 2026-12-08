package edu.usm.ppdk.domain.learning.service;
import edu.usm.ppdk.domain.curriculum.model.entity.ActivityItemEntity;
import edu.usm.ppdk.domain.identity.model.valobj.SupportSettingsVO;
import edu.usm.ppdk.domain.learning.model.entity.ItemEvidenceEntity;
import edu.usm.ppdk.domain.learning.model.valobj.*;
/** Interpret one visited item at a time. The shared service validates the overall item order, duration, and terminal state. */
public interface IItemEvidenceValidator {
    EvidenceFormatVO format();
    ItemOutcomeVO replay(ActivityItemEntity authored,SupportSettingsVO settings,ItemEvidenceEntity evidence);
}
