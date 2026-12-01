package edu.usm.ppdk.domain.curriculum.model.valobj;

import edu.usm.ppdk.types.exception.BusinessException;
import java.util.Map;

public record ContentResourceVO(String url, String sha256, long bytes, String mediaType) {
    private static final Map<String, String> MEDIA = Map.of("svg", "image/svg+xml", "png", "image/png",
            "jpg", "image/jpeg", "jpeg", "image/jpeg", "wav", "audio/wav", "mp3", "audio/mpeg");

    public ContentResourceVO {
        url = ContentRules.url(url);
        sha256 = ContentRules.hash(sha256);
        if (bytes < 1 || bytes > 5L * 1024 * 1024 || !MEDIA.get(url.substring(url.lastIndexOf('.') + 1)).equals(mediaType)) {
            throw BusinessException.invalid("resources", "Resource size or media type is invalid");
        }
    }
}
