package edu.usm.ppdk.domain.learning.model.entity;
import edu.usm.ppdk.domain.learning.model.valobj.*;
import java.util.List;
public record ItemEvidenceEntity(String itemId,boolean visited,long activeMs,List<EvidenceEventVO> events) {
    public ItemEvidenceEntity {
        itemId=EvidenceRules.text(itemId,"itemId");
        activeMs=EvidenceRules.duration(activeMs,"items["+itemId+"].activeMs");
        events=EvidenceRules.copy(events,0,2000,"items["+itemId+"].events");
    }
}
