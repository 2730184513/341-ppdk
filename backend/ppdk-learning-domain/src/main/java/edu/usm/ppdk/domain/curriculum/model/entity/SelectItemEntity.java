package edu.usm.ppdk.domain.curriculum.model.entity;

import edu.usm.ppdk.domain.curriculum.model.valobj.ActivityChoiceVO;
import edu.usm.ppdk.domain.curriculum.model.valobj.ContentRules;
import edu.usm.ppdk.types.exception.BusinessException;
import java.util.List;

public record SelectItemEntity(String id, String instruction, String instructionAudioUrl,
                               List<ActivityChoiceVO> choices, String correctChoiceId) implements ActivityItemEntity {
    public SelectItemEntity {
        id = ContentRules.text(id, 64, "item.id");
        instruction = ContentRules.text(instruction, 200, "item.instruction");
        instructionAudioUrl = ContentRules.url(instructionAudioUrl);
        choices = ContentRules.copy(choices, 3, 3, "choices");
        correctChoiceId = ContentRules.text(correctChoiceId, 64, "correctChoiceId");
        if (choices.stream().map(ActivityChoiceVO::id).distinct().count() != 3
                || !choices.stream().map(ActivityChoiceVO::id).toList().contains(correctChoiceId)) {
            throw BusinessException.invalid("choices", "Three unique choices and exactly one existing answer are required");
        }
    }

    @Override public String type() { return "SELECT_ONE"; }
    @Override public List<ActivityChoiceVO> options() { return choices; }

    public List<ActivityChoiceVO> executableChoices(int optionCount) {
        if (optionCount == 3) return choices;
        if (optionCount != 2) throw BusinessException.invalid("optionCount", "Option count must be two or three");
        String distractor = choices.stream().map(ActivityChoiceVO::id).filter(id -> !id.equals(correctChoiceId)).findFirst().orElseThrow();
        return choices.stream().filter(c -> c.id().equals(correctChoiceId) || c.id().equals(distractor)).toList();
    }
}
