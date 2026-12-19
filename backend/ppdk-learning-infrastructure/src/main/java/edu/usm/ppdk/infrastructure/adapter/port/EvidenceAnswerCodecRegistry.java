package edu.usm.ppdk.infrastructure.adapter.port;

import edu.usm.ppdk.domain.learning.model.valobj.EvidenceAnswerVO;
import edu.usm.ppdk.domain.learning.model.valobj.OrderAnswerVO;
import edu.usm.ppdk.domain.learning.model.valobj.SelectAnswerVO;
import edu.usm.ppdk.types.exception.BusinessException;
import java.text.Normalizer;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.BiFunction;

/**
 * Registry for strict attempt evidence answer decoding and Java 21 exhaustive canonical encoding (BE-13).
 */
public final class EvidenceAnswerCodecRegistry {
    private final Map<String, BiFunction<Map<?, ?>, String, EvidenceAnswerVO>> readers;

    public EvidenceAnswerCodecRegistry(Map<String, BiFunction<Map<?, ?>, String, EvidenceAnswerVO>> readers) {
        if (readers == null || readers.isEmpty()) {
            throw new IllegalArgumentException("At least one evidence answer codec is required");
        }
        this.readers = Map.copyOf(readers);
    }

    public static EvidenceAnswerCodecRegistry defaults() {
        var map = new LinkedHashMap<String, BiFunction<Map<?, ?>, String, EvidenceAnswerVO>>();
        map.put("SELECT_ONE", EvidenceAnswerCodecRegistry::readSelectOne);
        map.put("ORDER_STEPS", EvidenceAnswerCodecRegistry::readOrderSteps);
        return new EvidenceAnswerCodecRegistry(map);
    }

    public EvidenceAnswerVO read(Map<?, ?> answer, String path) {
        String type = text(answer, "type", path + ".type", 32);
        var reader = readers.get(type);
        if (reader == null) {
            throw invalid(path + ".type");
        }
        return reader.apply(answer, path);
    }

    public Map<String, Object> write(EvidenceAnswerVO answer) {
        return switch (answer) {
            case SelectAnswerVO select -> new TreeMap<>(Map.of("type", select.type(), "selectedChoiceId", select.selectedChoiceId()));
            case OrderAnswerVO order -> new TreeMap<>(Map.of("type", order.type(), "orderedCardIds", order.orderedCardIds()));
        };
    }

    private static EvidenceAnswerVO readSelectOne(Map<?, ?> a, String path) {
        fields(a, Set.of("type", "selectedChoiceId"), path);
        return new SelectAnswerVO(text(a, "selectedChoiceId", path + ".selectedChoiceId", 64));
    }

    private static EvidenceAnswerVO readOrderSteps(Map<?, ?> a, String path) {
        fields(a, Set.of("type", "orderedCardIds"), path);
        var cards = array(a.get("orderedCardIds"), path + ".orderedCardIds", 3, 3).stream()
                .map(v -> string(v, path + ".orderedCardIds", 64)).toList();
        if (cards.stream().distinct().count() != 3) {
            throw invalid(path + ".orderedCardIds");
        }
        return new OrderAnswerVO(cards);
    }

    private static BusinessException invalid(String path) {
        return BusinessException.invalid(path, "Document field is missing, unsupported or outside its allowed range");
    }

    private static List<?> array(Object value, String path, int min, int max) {
        if (!(value instanceof List<?> list) || list.size() < min || list.size() > max) throw invalid(path);
        return list;
    }

    private static void fields(Map<?, ?> map, Set<String> required, String path) {
        if (!map.keySet().equals(required)) throw invalid(path);
    }

    private static String text(Map<?, ?> m, String key, String path, int max) {
        return string(m.get(key), path, max);
    }

    private static String string(Object value, String path, int max) {
        if (!(value instanceof String s) || s.isEmpty() || s.codePointCount(0, s.length()) > max) throw invalid(path);
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (Character.isHighSurrogate(c)) {
                if (++i == s.length() || !Character.isLowSurrogate(s.charAt(i))) throw invalid(path);
            } else if (Character.isLowSurrogate(c) || c == 0) {
                throw invalid(path);
            }
        }
        return Normalizer.normalize(s, Normalizer.Form.NFC);
    }
}
