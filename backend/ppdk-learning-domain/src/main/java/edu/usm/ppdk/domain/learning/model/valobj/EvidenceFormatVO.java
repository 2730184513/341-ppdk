package edu.usm.ppdk.domain.learning.model.valobj;
import java.util.Objects;
public record EvidenceFormatVO(String type,int schemaVersion,int payloadVersion) {
    public EvidenceFormatVO {Objects.requireNonNull(type);if(type.isBlank() || schemaVersion<1 || payloadVersion<1)throw new IllegalArgumentException("Invalid evidence format key");}
}
