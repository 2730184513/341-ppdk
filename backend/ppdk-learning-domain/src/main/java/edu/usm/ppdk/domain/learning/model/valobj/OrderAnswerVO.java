package edu.usm.ppdk.domain.learning.model.valobj;
import java.util.List;
/** 完整三卡答案；排列的内容归属与示范规则由ORDER重放策略负责。 */
public record OrderAnswerVO(List<String> orderedCardIds) implements EvidenceAnswerVO {
    public OrderAnswerVO {
        orderedCardIds=EvidenceRules.copy(orderedCardIds,3,3,"answer.orderedCardIds").stream().map(id->EvidenceRules.text(id,"answer.orderedCardIds")).toList();
        if(orderedCardIds.stream().distinct().count()!=3)throw EvidenceRules.invalid("answer.orderedCardIds","Three distinct card identifiers are required");
    }
    public String type() {return "ORDER_STEPS";}
}
