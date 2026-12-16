package edu.usm.ppdk.domain.curriculum;

import edu.usm.ppdk.domain.curriculum.model.aggregate.ActivityVersionAggregate;
import edu.usm.ppdk.domain.curriculum.model.entity.ActivityItemEntity;
import edu.usm.ppdk.domain.curriculum.model.entity.OrderItemEntity;
import edu.usm.ppdk.domain.curriculum.model.entity.SelectItemEntity;
import edu.usm.ppdk.domain.curriculum.model.valobj.ActivityChoiceVO;
import edu.usm.ppdk.domain.curriculum.model.valobj.ActivityKeyVO;
import edu.usm.ppdk.domain.curriculum.model.valobj.ContentResourceVO;
import edu.usm.ppdk.types.exception.BusinessException;
import org.junit.jupiter.api.Test;
import java.util.ArrayList;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

class ActivityVersionTest {
    private static final String HASH = "0".repeat(64);
    private final List<ActivityChoiceVO> choices = List.of(choice("a"), choice("b"), choice("c"));

    private ActivityChoiceVO choice(String id) { return new ActivityChoiceVO(id, id, "/content/demo/v1/" + id + ".svg", null); }
    private SelectItemEntity select(String id) { return new SelectItemEntity(id, "Find the cup.", "/content/demo/v1/find.wav", choices, "c"); }
    private List<ContentResourceVO> resources() {
        var result = new ArrayList<ContentResourceVO>();
        result.add(new ContentResourceVO("/content/demo/v1/find.wav", HASH, 100, "audio/wav"));
        for (var c : choices) result.add(new ContentResourceVO(c.imageUrl(), HASH, 100, "image/svg+xml"));
        return result;
    }
    private ActivityVersionAggregate activity(String type, int schema, List<ActivityItemEntity> items, List<ContentResourceVO> resources) {
        return new ActivityVersionAggregate(new ActivityKeyVO("demo", 1), "Demo", type, schema, "en", items, resources, HASH);
    }

    @Test void freezesNestedAuthorCollectionsAndNormalizesUnicode() {
        var source = new ArrayList<ActivityChoiceVO>(choices);
        var item = new SelectItemEntity("cafe\u0301", "Find the cup.", "/content/demo/v1/find.wav", source, "c");
        source.clear();
        var resources = resources();
        var activity = activity("SELECT_ONE", 1, List.of(item), resources);
        resources.clear();
        assertEquals("café", activity.items().getFirst().id());
        assertEquals(3, item.choices().size());
        assertEquals(4, activity.resources().size());
        assertThrows(UnsupportedOperationException.class, () -> item.choices().clear());
        assertThrows(UnsupportedOperationException.class, () -> activity.items().clear());
    }

    @Test void twoChoiceDerivationPreservesAuthorOrderAndFirstDistractor() {
        var item = select("one");
        assertEquals(List.of("a", "c"), item.executableChoices(2).stream().map(ActivityChoiceVO::id).toList());
        assertEquals(choices, item.executableChoices(3));
        assertThrows(BusinessException.class, () -> item.executableChoices(1));
    }

    @Test void rejectsUnknownEngineSchemaAndMixedItems() {
        assertThrows(BusinessException.class, () -> activity("UNKNOWN", 1, List.of(select("one")), resources()));
        assertThrows(BusinessException.class, () -> activity("SELECT_ONE", 2, List.of(select("one")), resources()));
        assertThrows(BusinessException.class, () -> activity("ORDER_STEPS", 1, List.of(select("one")), resources()));
    }

    @Test void supportsEnAndMsLocalesAndRejectsOthers() {
        var ms = new ActivityVersionAggregate(new ActivityKeyVO("demo-ms", 1), "Asas", "SELECT_ONE", 1, "ms", List.of(select("one")), resources(), HASH);
        assertEquals("ms", ms.locale());
        for (String unsupported : List.of("fr", "zh", "EN", "MS", "")) {
            assertThrows(BusinessException.class, () -> new ActivityVersionAggregate(new ActivityKeyVO("demo-bad", 1), "Demo", "SELECT_ONE", 1, unsupported, List.of(select("one")), resources(), HASH));
        }
        assertThrows(BusinessException.class, () -> new ActivityVersionAggregate(new ActivityKeyVO("demo-null", 1), "Demo", "SELECT_ONE", 1, null, List.of(select("one")), resources(), HASH));
    }

    @Test void rejectsMissingDuplicateAndWrongKindResourceReferences() {
        var rs = resources(); rs.removeLast();
        assertThrows(BusinessException.class, () -> activity("SELECT_ONE", 1, List.of(select("one")), rs));
        var duplicate = resources(); duplicate.add(duplicate.getFirst());
        assertThrows(BusinessException.class, () -> activity("SELECT_ONE", 1, List.of(select("one")), duplicate));
        var wrong = new SelectItemEntity("one", "Find the cup.", choices.getFirst().imageUrl(), choices, "c");
        assertThrows(BusinessException.class, () -> activity("SELECT_ONE", 1, List.of(wrong), resources()));
    }

    @Test void rejectsDuplicateIdsAfterUnicodeNormalizationAndInvalidAnswers() {
        assertThrows(BusinessException.class, () -> activity("SELECT_ONE", 1, List.of(select("café"), select("cafe\u0301")), resources()));
        assertThrows(BusinessException.class, () -> new SelectItemEntity("one", "Find.", "/content/demo/v1/find.wav", choices, "missing"));
        assertThrows(BusinessException.class, () -> new SelectItemEntity("one", "Find.", "/content/demo/v1/find.wav", List.of(choices.get(0), choices.get(0), choices.get(2)), "c"));
    }

    @Test void orderRequiresThreeUniqueCardsAndExactAnswerPermutation() {
        var item = new OrderItemEntity("order", "Put in order.", "/content/demo/v1/find.wav", choices, List.of("c", "a", "b"));
        assertEquals(3, activity("ORDER_STEPS", 1, List.of(item), resources()).items().getFirst().options().size());
        assertThrows(BusinessException.class, () -> new OrderItemEntity("order", "Put in order.", "/content/demo/v1/find.wav", choices, List.of("a", "a", "c")));
        assertThrows(BusinessException.class, () -> new OrderItemEntity("order", "Put in order.", "/content/demo/v1/find.wav", choices, List.of("a", "b", "missing")));
    }

    @Test void boundsResourceSizesAndDeduplicatedBundleBudget() {
        for (long bytes : new long[]{0, 5L * 1024 * 1024 + 1}) {
            assertThrows(BusinessException.class, () -> new ContentResourceVO("/content/demo/v1/a.svg", HASH, bytes, "image/svg+xml"));
        }
        var rs = resources();
        for (int i = 0; i < 7; i++) rs.add(new ContentResourceVO("/content/demo/v1/extra-" + i + ".svg", HASH, 5L * 1024 * 1024, "image/svg+xml"));
        assertThrows(BusinessException.class, () -> activity("SELECT_ONE", 1, List.of(select("one")), rs));
        assertThrows(BusinessException.class, () -> activity("SELECT_ONE", 1, List.of(), resources()));
        assertThrows(BusinessException.class, () -> activity("SELECT_ONE", 1, java.util.stream.IntStream.range(0,21).mapToObj(i -> (ActivityItemEntity)select("i"+i)).toList(), resources()));
    }

    @Test void rejectsTraversalAliasesExternalUrlsAndInvalidMediaHash() {
        for (String url : List.of("https://example.com/a.svg", "/content/demo/v1/../a.svg", "/content/demo/v1/%2e.svg", "/content/demo/v1/a.svg?q=1", "/content/demo/v1/a.svg#x", "/content//demo/v1/a.svg")) {
            assertThrows(BusinessException.class, () -> new ContentResourceVO(url, HASH, 100, "image/svg+xml"));
        }
        assertThrows(BusinessException.class, () -> new ContentResourceVO("/content/demo/v1/a.svg", "x".repeat(64), 100, "image/svg+xml"));
        assertThrows(BusinessException.class, () -> new ContentResourceVO("/content/demo/v1/a.svg", HASH, 100, "audio/wav"));
        assertThrows(BusinessException.class, () -> new ActivityChoiceVO("a", "\ud800", "/content/demo/v1/a.svg", null));
    }
}
