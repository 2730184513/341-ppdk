package edu.usm.ppdk.infrastructure.adapter.port;

import edu.usm.ppdk.domain.curriculum.model.aggregate.ActivityVersionAggregate;
import edu.usm.ppdk.types.exception.BusinessException;
import java.io.IOException;
import java.util.Objects;

/** Read actual classpath bytes during the controlled load to verify each digest and size. */
public final class ContentResourceVerifier {
    private final ClassLoader loader;

    public ContentResourceVerifier(ClassLoader loader) {
        this.loader = Objects.requireNonNull(loader);
    }

    public void verify(ActivityVersionAggregate activity) {
        for (var resource : activity.resources()) {
            try (var input = loader.getResourceAsStream("static" + resource.url())) {
                if (input == null) throw invalid();
                byte[] bytes = input.readNBytes(5 * 1024 * 1024 + 1);
                if (bytes.length != resource.bytes() || !ActivityDefinitionCodec.sha256(bytes).equals(resource.sha256())) throw invalid();
            } catch (IOException failure) {
                throw invalid();
            }
        }
    }

    private static BusinessException invalid() {
        return BusinessException.invalid("resources", "Actual content resource is missing or does not match its identity");
    }
}
