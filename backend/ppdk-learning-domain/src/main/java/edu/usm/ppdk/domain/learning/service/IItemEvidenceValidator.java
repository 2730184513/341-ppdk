package edu.usm.ppdk.domain.learning.service;
import edu.usm.ppdk.domain.curriculum.model.entity.ActivityItemEntity;
import edu.usm.ppdk.domain.identity.model.valobj.SupportSettingsVO;
import edu.usm.ppdk.domain.learning.model.entity.ItemEvidenceEntity;
import edu.usm.ppdk.domain.learning.model.valobj.*;
/** 只解释已访问的单题；共用服务拥有全执行题序、时长和终态约束。 */
public interface IItemEvidenceValidator {
    EvidenceFormatVO format();
    ItemOutcomeVO replay(ActivityItemEntity authored,SupportSettingsVO settings,ItemEvidenceEntity evidence);
}
