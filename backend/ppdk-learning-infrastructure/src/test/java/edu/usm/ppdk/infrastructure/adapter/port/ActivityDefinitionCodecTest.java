package edu.usm.ppdk.infrastructure.adapter.port;

import edu.usm.ppdk.domain.curriculum.model.aggregate.ActivityVersionAggregate;
import edu.usm.ppdk.domain.curriculum.model.entity.SelectItemEntity;
import edu.usm.ppdk.domain.curriculum.model.valobj.*;
import edu.usm.ppdk.types.exception.BusinessException;
import org.junit.jupiter.api.Test;
import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

class ActivityDefinitionCodecTest {
    private final ActivityDefinitionCodec codec = new ActivityDefinitionCodec();
    private final byte[] bytes = "Actual test resource bytes".getBytes(java.nio.charset.StandardCharsets.UTF_8);

    private ActivityVersionAggregate fixture() {
        var choices = List.of(new ActivityChoiceVO("a", "A", "/content/demo/v1/a.svg", null),
                new ActivityChoiceVO("b", "B", "/content/demo/v1/b.svg", null), new ActivityChoiceVO("c", "C", "/content/demo/v1/c.svg", null));
        var resources = new ArrayList<ContentResourceVO>();
        for (var choice : choices) resources.add(new ContentResourceVO(choice.imageUrl(), ActivityDefinitionCodec.sha256(bytes), bytes.length, "image/svg+xml"));
        resources.add(new ContentResourceVO("/content/demo/v1/find.wav", ActivityDefinitionCodec.sha256(bytes), bytes.length, "audio/wav"));
        var item = new SelectItemEntity("one", "Find the cup.", "/content/demo/v1/find.wav", choices, "c");
        return new ActivityVersionAggregate(new ActivityKeyVO("demo", 1), "Café", "SELECT_ONE", 1, "en", List.of(item), resources, "0".repeat(64));
    }

    private String validJson() {
        var value = fixture();
        return codec.write(value).replace(value.digest(), codec.digest(value));
    }

    @Test void canonicalRoundTripNormalizesNfcAndIgnoresResourceAuthorOrder() {
        String source = validJson();
        var read = codec.read(source.replace("Café", "Cafe\u0301"));
        assertEquals(source, codec.write(read));
        var rs = new ArrayList<>(read.resources()); java.util.Collections.reverse(rs);
        var reordered = new ActivityVersionAggregate(read.key(), read.title(), read.type(), read.schemaVersion(), read.locale(), read.items(), rs, read.digest());
        assertEquals(read.digest(), codec.digest(reordered));
    }

    @Test void rejectsTamperedDigestAndDeclaredCount() {
        assertThrows(BusinessException.class, () -> codec.read(validJson().replace("Find the cup.", "Find the shoe.")));
        assertThrows(BusinessException.class, () -> codec.read(validJson().replace("\"itemCount\":1", "\"itemCount\":2")));
        var value = fixture();
        var item = (SelectItemEntity)value.items().getFirst();
        var reversed = new ArrayList<>(item.choices()); java.util.Collections.reverse(reversed);
        var changed = new ActivityVersionAggregate(value.key(), value.title(), value.type(), 1, "en",
                List.of(new SelectItemEntity(item.id(), item.instruction(), item.instructionAudioUrl(), reversed, item.correctChoiceId())), value.resources(), value.digest());
        assertNotEquals(codec.digest(value), codec.digest(changed));
    }

    @Test void rejectsUnknownFieldsTypesEnginesDuplicatesAndTrailingInput() {
        String source = validJson();
        for (String bad : List.of(source.replace("\"version\":1", "\"version\":1.0"),
                source.replace("\"version\":1", "\"version\":\"1\""),
                source.replace("\"version\":1", "\"version\":1,\"version\":1"),
                source.replace("\"schemaVersion\":1", "\"schemaVersion\":2"),
                source.replace("SELECT_ONE", "UNKNOWN"), source.substring(0, source.length()-1) + ",\"unknown\":true}",
                source + " {}", "null")) {
            assertThrows(RuntimeException.class, () -> codec.read(bad));
        }
    }

    @Test void actualResourceVerifierChecksExistenceHashAndBytesIndependently() {
        var activity = codec.read(validJson());
        var matching = new ClassLoader(null) {
            @Override public InputStream getResourceAsStream(String name) { return new ByteArrayInputStream(bytes); }
        };
        assertDoesNotThrow(() -> new ContentResourceVerifier(matching).verify(activity));
        var absent = new ClassLoader(null) { @Override public InputStream getResourceAsStream(String name) { return null; } };
        assertThrows(BusinessException.class, () -> new ContentResourceVerifier(absent).verify(activity));
        var corrupt = new ClassLoader(null) {
            @Override public InputStream getResourceAsStream(String name) { return new ByteArrayInputStream("tampered".getBytes()); }
        };
        assertThrows(BusinessException.class, () -> new ContentResourceVerifier(corrupt).verify(activity));
    }

    @Test void resourceVerifierCachesVerifiedImmutableKeysAndStillRejectsTamperedIdentity() {
        var activity = codec.read(validJson());
        var reads = new java.util.concurrent.atomic.AtomicInteger();
        var counting = new ClassLoader(null) {
            @Override public InputStream getResourceAsStream(String name) {
                reads.incrementAndGet();
                return new ByteArrayInputStream(bytes);
            }
        };
        var verifier = new ContentResourceVerifier(counting);
        verifier.verify(activity);
        assertEquals(activity.resources().size(), reads.get());
        // Repeated verification hits thread-safe (url, sha256, bytes) cache with zero additional I/O
        verifier.verify(activity);
        assertEquals(activity.resources().size(), reads.get());
        // Tampered sha256 misses cache and is strictly rejected without polluting cache
        var tamperedResources = new ArrayList<>(activity.resources());
        var first = tamperedResources.getFirst();
        tamperedResources.set(0, new ContentResourceVO(first.url(), "f".repeat(64), first.bytes(), first.mediaType()));
        var tampered = new ActivityVersionAggregate(activity.key(), activity.title(), activity.type(),
                activity.schemaVersion(), activity.locale(), activity.items(), tamperedResources, activity.digest());
        assertThrows(BusinessException.class, () -> verifier.verify(tampered));
        assertThrows(BusinessException.class, () -> verifier.verify(tampered));
        // Valid original identity remains valid
        assertDoesNotThrow(() -> verifier.verify(activity));
    }
}
