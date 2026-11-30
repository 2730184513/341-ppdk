package edu.usm.ppdk.domain.curriculum.model.entity;

import edu.usm.ppdk.domain.curriculum.model.valobj.ActivityChoiceVO;
import edu.usm.ppdk.domain.curriculum.model.valobj.ContentRules;
import edu.usm.ppdk.types.exception.BusinessException;
import java.util.HashSet;
import java.util.List;

public record OrderItemEntity(String id, String instruction, String instructionAudioUrl,
                              List<ActivityChoiceVO> cards, List<String> correctOrder) implements ActivityItemEntity {
    public OrderItemEntity {
        id = ContentRules.text(id, 64, "item.id");
        instruction = ContentRules.text(instruction, 200, "item.instruction");
        instructionAudioUrl = ContentRules.url(instructionAudioUrl);
        cards = ContentRules.copy(cards, 3, 3, "cards");
        correctOrder = ContentRules.copy(correctOrder, 3, 3, "correctOrder").stream()
                .map(value -> ContentRules.text(value, 64, "correctOrder")).toList();
        var cardIds = cards.stream().map(ActivityChoiceVO::id).toList();
        if (new HashSet<>(cardIds).size() != 3 || new HashSet<>(correctOrder).size() != 3
                || !new HashSet<>(cardIds).equals(new HashSet<>(correctOrder))) {
            throw BusinessException.invalid("correctOrder", "Correct order must be a permutation of three unique cards");
        }
    }

    @Override public String type() { return "ORDER_STEPS"; }
    @Override public List<ActivityChoiceVO> options() { return cards; }
}
