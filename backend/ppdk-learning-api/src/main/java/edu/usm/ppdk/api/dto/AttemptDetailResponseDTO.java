package edu.usm.ppdk.api.dto;
import java.time.Instant;
import java.util.*;
public record AttemptDetailResponseDTO(AttemptReceiptResponseDTO receipt,String activityId,int activityVersion,SupportSettingsDTO settings,
                                        UUID deviceId,Instant occurredAt,long activeMs,List<ItemOutcomeResponseDTO> items,String adultAssistance,
                                        ContextInfoResponseDTO context,LearningBundleResponseDTO bundle,Map<String,Object> evidence) {
    public AttemptDetailResponseDTO {items=List.copyOf(items);evidence=Map.copyOf(evidence);}
}
