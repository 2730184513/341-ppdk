package edu.usm.ppdk.domain.learning.model.valobj;
public record SelectAnswerVO(String selectedChoiceId) implements EvidenceAnswerVO {
    public SelectAnswerVO {selectedChoiceId=EvidenceRules.text(selectedChoiceId,"answer.selectedChoiceId");}
    public String type() {return "SELECT_ONE";}
}
