package edu.usm.ppdk.cases.curriculum;
import edu.usm.ppdk.api.dto.*;
import edu.usm.ppdk.domain.curriculum.model.aggregate.ActivityVersionAggregate;
import edu.usm.ppdk.domain.curriculum.model.entity.SelectItemEntity;
import edu.usm.ppdk.domain.curriculum.model.entity.OrderItemEntity;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
/** Map wire values only. The catalog and frozen bundle share the same union field semantics. */
public final class ActivityViews {
    private ActivityViews() { }
    public static ActivityDefinitionResponseDTO definition(ActivityVersionAggregate a) {
        List<Map<String,Object>> items=a.items().stream().map(item -> {
            var result=new LinkedHashMap<String,Object>();
            result.put("id",item.id());result.put("instruction",item.instruction());result.put("instructionAudioUrl",item.instructionAudioUrl());result.put("type",item.type());
            result.put(item instanceof SelectItemEntity ? "choices" : "cards",item.options().stream().map(choice -> {
                var value=new LinkedHashMap<String,Object>();value.put("id",choice.id());value.put("label",choice.label());value.put("imageUrl",choice.imageUrl());
                if(choice.audioUrl()!=null)value.put("audioUrl",choice.audioUrl());return Map.copyOf(value);
            }).toList());
            if(item instanceof SelectItemEntity select)result.put("correctChoiceId",select.correctChoiceId());
            else result.put("correctOrder",((OrderItemEntity)item).correctOrder());
            return Map.copyOf(result);
        }).toList();
        return new ActivityDefinitionResponseDTO(a.key().id(),a.key().version(),a.title(),a.type(),a.schemaVersion(),a.locale(),a.itemCount(),a.digest(),items,
                a.resources().stream().map(r -> new ResourceResponseDTO(r.url(),r.sha256(),r.bytes(),r.mediaType())).toList());
    }
}
