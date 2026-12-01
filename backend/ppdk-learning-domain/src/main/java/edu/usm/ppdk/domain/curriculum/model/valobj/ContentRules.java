package edu.usm.ppdk.domain.curriculum.model.valobj;

import edu.usm.ppdk.types.exception.BusinessException;
import java.text.Normalizer;
import java.util.List;

/** Shared constraints for individual authored content values. This class has no file, JSON, or framework dependencies. */
public final class ContentRules {
    private ContentRules() { }

    public static String text(String value, int max, String field) {
        if (value == null || value.isBlank() || value.codePointCount(0, value.length()) > max) {
            throw BusinessException.invalid(field, "Content text is missing or too long");
        }
        for (int i = 0; i < value.length(); i++) {
            char ch = value.charAt(i);
            if (Character.isHighSurrogate(ch)) {
                if (++i == value.length() || !Character.isLowSurrogate(value.charAt(i))) {
                    throw BusinessException.invalid(field, "Invalid Unicode content");
                }
            } else if (Character.isLowSurrogate(ch) || ch == 0) {
                throw BusinessException.invalid(field, "Invalid Unicode content");
            }
        }
        return Normalizer.normalize(value, Normalizer.Form.NFC);
    }

    public static String url(String value) {
        if (value == null || !value.matches("/content/[a-z0-9-]+/v[1-9][0-9]*/[a-z0-9-]+\\.(svg|png|jpg|jpeg|wav|mp3)")) {
            throw BusinessException.invalid("resources.url", "Only canonical local content URLs are allowed");
        }
        return value;
    }

    public static String hash(String value) {
        if (value == null || !value.matches("[a-f0-9]{64}")) {
            throw BusinessException.invalid("digest", "A lowercase SHA-256 is required");
        }
        return value;
    }

    public static <T> List<T> copy(List<T> values, int minimum, int maximum, String field) {
        if (values == null || values.size() < minimum || values.size() > maximum || values.stream().anyMatch(v -> v == null)) {
            throw BusinessException.invalid(field, "Content collection size or value is invalid");
        }
        return List.copyOf(values);
    }
}
