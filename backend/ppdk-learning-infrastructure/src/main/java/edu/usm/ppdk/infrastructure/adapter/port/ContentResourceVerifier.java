package edu.usm.ppdk.infrastructure.adapter.port;

import edu.usm.ppdk.domain.curriculum.model.aggregate.ActivityVersionAggregate;
import edu.usm.ppdk.types.exception.BusinessException;
import java.io.IOException;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 受控导入与上下文准备/激活前校验实际 classpath 字节；不信任清单声称的 hash 或大小。
 * 对已通过校验的不可变 classpath 资源按 (url, sha256, bytes) 缓存结果，缺失或篡改始终拒绝且不缓存。
 */
public final class ContentResourceVerifier {
    private record VerifiedKey(String url, String sha256, long bytes) { }

    private final ClassLoader loader;
    private final Set<VerifiedKey> verifiedCache = ConcurrentHashMap.newKeySet();

    public ContentResourceVerifier(ClassLoader loader) {
        this.loader = Objects.requireNonNull(loader);
    }

    public void verify(ActivityVersionAggregate activity) {
        for (var resource : activity.resources()) {
            var key = new VerifiedKey(resource.url(), resource.sha256(), resource.bytes());
            if (verifiedCache.contains(key)) {
                continue;
            }
            try (var input = loader.getResourceAsStream("static" + resource.url())) {
                if (input == null) throw invalid();
                byte[] bytes = input.readNBytes(5 * 1024 * 1024 + 1);
                if (bytes.length != resource.bytes() || !ActivityDefinitionCodec.sha256(bytes).equals(resource.sha256())) throw invalid();
                verifiedCache.add(key);
            } catch (IOException failure) {
                throw invalid();
            }
        }
    }

    private static BusinessException invalid() {
        return BusinessException.invalid("resources", "Actual content resource is missing or does not match its identity");
    }
}
