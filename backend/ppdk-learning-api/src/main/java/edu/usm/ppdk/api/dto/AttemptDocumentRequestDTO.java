package edu.usm.ppdk.api.dto;
import java.util.*;
/** Internal request carrier. The document port decodes the strict document shape and its unions before use. */
public record AttemptDocumentRequestDTO(Map<String,Object> document) {
    public AttemptDocumentRequestDTO {document=Collections.unmodifiableMap(new LinkedHashMap<>(document));}
}
