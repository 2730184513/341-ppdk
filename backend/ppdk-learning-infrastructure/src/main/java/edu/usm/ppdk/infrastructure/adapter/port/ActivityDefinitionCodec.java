package edu.usm.ppdk.infrastructure.adapter.port;

import edu.usm.ppdk.domain.curriculum.model.aggregate.ActivityVersionAggregate;
import edu.usm.ppdk.domain.curriculum.model.entity.ActivityItemEntity;
import edu.usm.ppdk.domain.curriculum.model.entity.OrderItemEntity;
import edu.usm.ppdk.domain.curriculum.model.entity.SelectItemEntity;
import edu.usm.ppdk.domain.curriculum.model.valobj.ActivityChoiceVO;
import edu.usm.ppdk.domain.curriculum.model.valobj.ActivityKeyVO;
import edu.usm.ppdk.domain.curriculum.model.valobj.ContentResourceVO;
import edu.usm.ppdk.types.exception.BusinessException;
import tools.jackson.core.StreamReadFeature;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.json.JsonMapper;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/** Decode JSON in the adapter. Reject unknown fields, duplicate keys, and type coercion for numeric values. */
public final class ActivityDefinitionCodec {
    private final JsonMapper json = JsonMapper.builder().enable(StreamReadFeature.STRICT_DUPLICATE_DETECTION)
            .enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS).build();

    public ActivityVersionAggregate read(String source) {
        Map<?, ?> data = json.readValue(source, Map.class);
        fields(data, Set.of("id", "version", "title", "type", "schemaVersion", "locale", "itemCount", "digest", "items", "resources"), Set.of());
        List<ActivityItemEntity> items = new ArrayList<>();
        for (Object entry : array(data, "items")) {
            Map<?, ?> item = object(entry);
            String type = text(item, "type");
            if (type.equals("SELECT_ONE")) {
                fields(item, Set.of("id", "instruction", "instructionAudioUrl", "type", "choices", "correctChoiceId"), Set.of());
                items.add(new SelectItemEntity(text(item, "id"), text(item, "instruction"), text(item, "instructionAudioUrl"), choices(item, "choices"), text(item, "correctChoiceId")));
            } else if (type.equals("ORDER_STEPS")) {
                fields(item, Set.of("id", "instruction", "instructionAudioUrl", "type", "cards", "correctOrder"), Set.of());
                List<String> order = array(item, "correctOrder").stream().map(value -> {
                    if (!(value instanceof String id)) throw invalid();
                    return id;
                }).toList();
                items.add(new OrderItemEntity(text(item, "id"), text(item, "instruction"), text(item, "instructionAudioUrl"), choices(item, "cards"), order));
            } else throw invalid();
        }
        List<ContentResourceVO> resources = new ArrayList<>();
        for (Object entry : array(data, "resources")) {
            var resource = object(entry);
            fields(resource, Set.of("url", "sha256", "bytes", "mediaType"), Set.of());
            resources.add(new ContentResourceVO(text(resource, "url"), text(resource, "sha256"), integer(resource, "bytes"), text(resource, "mediaType")));
        }
        var activity = new ActivityVersionAggregate(new ActivityKeyVO(text(data, "id"), integer(data, "version")),
                text(data, "title"), text(data, "type"), integer(data, "schemaVersion"), text(data, "locale"), items, resources, text(data, "digest"));
        if (integer(data, "itemCount") != activity.itemCount() || !digest(activity).equals(activity.digest())) {
            throw BusinessException.invalid("digest", "Activity item count or digest does not match canonical content");
        }
        return activity;
    }

    public String write(ActivityVersionAggregate activity) {
        return json.writeValueAsString(definition(activity, true));
    }

    public String digest(ActivityVersionAggregate activity) {
        return sha256(json.writeValueAsString(definition(activity, false)).getBytes(StandardCharsets.UTF_8));
    }

    public static String sha256(byte[] value) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(value));
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException("SHA-256 is unavailable", impossible);
        }
    }

    private Map<String, Object> definition(ActivityVersionAggregate activity, boolean includeDigest) {
        var data = new TreeMap<String, Object>();
        data.put("id", activity.key().id()); data.put("version", activity.key().version());
        data.put("title", activity.title()); data.put("type", activity.type());
        data.put("schemaVersion", activity.schemaVersion()); data.put("locale", activity.locale());
        data.put("itemCount", activity.itemCount());
        if (includeDigest) data.put("digest", activity.digest());
        data.put("items", activity.items().stream().map(item -> {
            var map = new TreeMap<String, Object>();
            map.put("id", item.id()); map.put("instruction", item.instruction());
            map.put("instructionAudioUrl", item.instructionAudioUrl()); map.put("type", item.type());
            map.put(item instanceof SelectItemEntity ? "choices" : "cards", item.options().stream().map(choice -> {
                var option = new TreeMap<String, Object>();
                option.put("id", choice.id()); option.put("label", choice.label()); option.put("imageUrl", choice.imageUrl());
                if (choice.audioUrl() != null) option.put("audioUrl", choice.audioUrl());
                return option;
            }).toList());
            if (item instanceof SelectItemEntity select) map.put("correctChoiceId", select.correctChoiceId());
            else map.put("correctOrder", ((OrderItemEntity) item).correctOrder());
            return map;
        }).toList());
        data.put("resources", activity.resources().stream().sorted(Comparator.comparing(ContentResourceVO::url))
                .map(resource -> new TreeMap<String, Object>(Map.of("url", resource.url(), "sha256", resource.sha256(),
                        "bytes", resource.bytes(), "mediaType", resource.mediaType()))).toList());
        return data;
    }

    private List<ActivityChoiceVO> choices(Map<?, ?> item, String key) {
        var result = new ArrayList<ActivityChoiceVO>();
        for (Object value : array(item, key)) {
            var choice = object(value);
            fields(choice, Set.of("id", "label", "imageUrl"), Set.of("audioUrl"));
            result.add(new ActivityChoiceVO(text(choice, "id"), text(choice, "label"), text(choice, "imageUrl"),
                    choice.containsKey("audioUrl") ? text(choice, "audioUrl") : null));
        }
        return result;
    }

    private static void fields(Map<?, ?> data, Set<String> required, Set<String> optional) {
        if (data == null || !data.keySet().containsAll(required)
                || data.keySet().stream().anyMatch(key -> !required.contains(key) && !optional.contains(key))) throw invalid();
    }
    private static Map<?, ?> object(Object value) {
        if (!(value instanceof Map<?, ?> map)) throw invalid();
        return map;
    }
    private static String text(Map<?, ?> data, String key) {
        if (!(data.get(key) instanceof String value)) throw invalid();
        return value;
    }
    private static int integer(Map<?, ?> data, String key) {
        if (!(data.get(key) instanceof Integer value)) throw invalid();
        return value;
    }
    private static List<?> array(Map<?, ?> data, String key) {
        if (!(data.get(key) instanceof List<?> value)) throw invalid();
        return value;
    }
    private static BusinessException invalid() {
        return BusinessException.invalid("content", "Content does not match the strict activity definition schema");
    }
}
