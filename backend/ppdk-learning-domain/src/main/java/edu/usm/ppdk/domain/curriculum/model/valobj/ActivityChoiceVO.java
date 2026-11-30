package edu.usm.ppdk.domain.curriculum.model.valobj;

public record ActivityChoiceVO(String id, String label, String imageUrl, String audioUrl) {
    public ActivityChoiceVO {
        id = ContentRules.text(id, 64, "choice.id");
        label = ContentRules.text(label, 100, "choice.label");
        imageUrl = ContentRules.url(imageUrl);
        if (audioUrl != null) audioUrl = ContentRules.url(audioUrl);
    }
}
