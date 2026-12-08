package edu.usm.ppdk.domain.learning.model.valobj;
public record CanonicalEvidenceVO(String text,String sha256) {
    public CanonicalEvidenceVO {
        if(text==null || text.isEmpty() || sha256==null || !sha256.matches("[0-9a-f]{64}"))throw new IllegalArgumentException("Invalid canonical evidence");
    }
}
