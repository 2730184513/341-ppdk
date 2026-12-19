package edu.usm.ppdk.infrastructure.adapter.port;

import edu.usm.ppdk.domain.curriculum.model.entity.ActivityItemEntity;
import edu.usm.ppdk.domain.curriculum.model.entity.OrderItemEntity;
import edu.usm.ppdk.domain.curriculum.model.entity.SelectItemEntity;
import edu.usm.ppdk.domain.curriculum.model.valobj.ActivityChoiceVO;
import edu.usm.ppdk.types.exception.BusinessException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.Function;

/**
 * Registry for strict activity item JSON decoding and Java 21 exhaustive canonical encoding (BE-13).
 */
public final class ActivityItemCodecRegistry {
    private final Map<String, Function<Map<?, ?>, ActivityItemEntity>> readers;

    public ActivityItemCodecRegistry(Map<String, Function<Map<?, ?>, ActivityItemEntity>> readers) {
        if (readers == null || readers.isEmpty()) {
            throw new IllegalArgumentException("At least one activity item codec is required");
        }
        this.readers = Map.copyOf(readers);
    }

    public static ActivityItemCodecRegistry defaults() {
        var map = new LinkedHashMap<String, Function<Map<?, ?>, ActivityItemEntity>>();
        map.put("SELECT_ONE", ActivityItemCodecRegistry::readSelectOne);
        map.put("ORDER_STEPS", ActivityItemCodecRegistry::readOrderSteps);
        return new ActivityItemCodecRegistry(map);
    }

    public ActivityItemEntity read(Map<?, ?> item) {
        String type = text(item, "type");
        var reader = readers.get(type);
        if (reader == null) {
            throw invalid();
        }
        return reader.apply(item);
    }

    public Map<String, Object> write(ActivityItemEntity item) {
        var map = new TreeMap<String, Object>();
        map.put("id", item.id());
        map.put("instruction", item.instruction());
        map.put("instructionAudioUrl", item.instructionAudioUrl());
        map.put("type", item.type());
        var options = item.options().stream().map(ActivityItemCodecRegistry::writeChoice).toList();
        switch (item) {
            case SelectItemEntity select -> {
                map.put("choices", options);
                map.put("correctChoiceId", select.correctChoiceId());
            }
            case OrderItemEntity order -> {
                map.put("cards", options);
                map.put("correctOrder", order.correctOrder());
            }
        }
        return map;
    }

    private static ActivityItemEntity readSelectOne(Map<?, ?> item) {
        fields(item, Set.of("id", "instruction", "instructionAudioUrl", "type", "choices", "correctChoiceId"), Set.of());
        return new SelectItemEntity(text(item, "id"), text(item, "instruction"), text(item, "instructionAudioUrl"),
                choices(item, "choices"), text(item, "correctChoiceId"));
    }

    private static ActivityItemEntity readOrderSteps(Map<?, ?> item) {
        fields(item, Set.of("id", "instruction", "instructionAudioUrl", "type", "cards", "correctOrder"), Set.of());
        List<String> order = array(item, "correctOrder").stream().map(value -> {
            if (!(value instanceof String id)) throw invalid();
            return id;
        }).toList();
        return new OrderItemEntity(text(item, "id"), text(item, "instruction"), text(item, "instructionAudioUrl"),
                choices(item, "cards"), order);
    }

    private static Map<String, Object> writeChoice(ActivityChoiceVO choice) {
        var option = new TreeMap<String, Object>();
        option.put("id", choice.id());
        option.put("label", choice.label());
        option.put("imageUrl", choice.imageUrl());
        if (choice.audioUrl() != null) {
            option.put("audioUrl", choice.audioUrl());
        }
        return option;
    }

    private static List<ActivityChoiceVO> choices(Map<?, ?> item, String key) {
        var result = new ArrayList<ActivityChoiceVO>();
        for (Object value : array(item, key)) {
            var choice = object(value);
            fields(choice, Set.of("id", "label", "imageUrl"), Set.of("audioUrl"));
            result.add(new ActivityChoiceVO(text(choice, "id"), text(choice, "label"), text(choice, "imageUrl"),
                    choice.containsKey("audioUrl") ? text(choice, "audioUrl") : null));
        }
        return result;
    }

    static void fields(Map<?, ?> data, Set<String> required, Set<String> optional) {
        if (data == null || !data.keySet().containsAll(required)
                || data.keySet().stream().anyMatch(key -> !required.contains(key) && !optional.contains(key))) {
            throw invalid();
        }
    }

    static Map<?, ?> object(Object value) {
        if (!(value instanceof Map<?, ?> map)) throw invalid();
        return map;
    }

    static String text(Map<?, ?> data, String key) {
        if (!(data.get(key) instanceof String value)) throw invalid();
        return value;
    }

    static List<?> array(Map<?, ?> data, String key) {
        if (!(data.get(key) instanceof List<?> value)) throw invalid();
        return value;
    }

    static BusinessException invalid() {
        return BusinessException.invalid("content", "Content does not match the strict activity definition schema");
    }
}
