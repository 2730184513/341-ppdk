package edu.usm.ppdk.domain.learning.model.valobj;
public sealed interface EvidenceAnswerVO permits SelectAnswerVO,OrderAnswerVO {
    String type();
}
