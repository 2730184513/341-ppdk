package edu.usm.ppdk.domain.curriculum.model.aggregate;

import edu.usm.ppdk.domain.curriculum.model.entity.ActivityItemEntity;
import edu.usm.ppdk.domain.curriculum.model.valobj.ActivityKeyVO;
import edu.usm.ppdk.domain.curriculum.model.valobj.ContentResourceVO;
import edu.usm.ppdk.domain.curriculum.model.valobj.ContentRules;
import edu.usm.ppdk.types.exception.BusinessException;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/** 完整不可变作者版本；摘要/实际文件校验由导入适配器完成后才交给仓储。 */
public record ActivityVersionAggregate(ActivityKeyVO key, String title, String type, int schemaVersion,
                                       String locale, List<ActivityItemEntity> items,
                                       List<ContentResourceVO> resources, String digest) {
    private static final Set<String> SUPPORTED_LOCALES = Set.of("en", "ms");

    public ActivityVersionAggregate {
        Objects.requireNonNull(key, "Activity key is required");
        title = ContentRules.text(title, 100, "title");
        if (!("SELECT_ONE".equals(type) || "ORDER_STEPS".equals(type)) || schemaVersion != 1
                || locale == null || !SUPPORTED_LOCALES.contains(locale)) {
            throw BusinessException.invalid("type", "Unsupported content engine, schema or locale");
        }
        items = ContentRules.copy(items, 1, 20, "items");
        resources = ContentRules.copy(resources, 1, 100, "resources");
        digest = ContentRules.hash(digest);
        var ids = new java.util.HashSet<String>();
        Map<String, ContentResourceVO> byUrl = new HashMap<>();
        long bytes = 0;
        for (var resource : resources) {
            if (byUrl.putIfAbsent(resource.url(), resource) != null) {
                throw BusinessException.invalid("resources", "Duplicate resource URL");
            }
            bytes += resource.bytes();
        }
        if (bytes > 30L * 1024 * 1024) throw BusinessException.invalid("resources", "Content bundle exceeds 30 MiB");
        for (var item : items) {
            if (!ids.add(item.id()) || !item.type().equals(type)) {
                throw BusinessException.invalid("items", "Duplicate item ID or mismatched item type");
            }
            requireMedia(byUrl, item.instructionAudioUrl(), "audio/");
            for (var choice : item.options()) {
                requireMedia(byUrl, choice.imageUrl(), "image/");
                if (choice.audioUrl() != null) requireMedia(byUrl, choice.audioUrl(), "audio/");
            }
        }
    }

    private static void requireMedia(Map<String, ContentResourceVO> resources, String url, String prefix) {
        var resource = resources.get(url);
        if (resource == null || !resource.mediaType().startsWith(prefix)) {
            throw BusinessException.invalid("resources", "Missing resource reference or wrong media kind");
        }
    }

    public int itemCount() { return items.size(); }
}
