package edu.usm.ppdk.domain.learning.model.valobj;
import java.util.Locale;
public enum OutcomeKindVO {
    CORRECT_FIRST, CORRECT_AFTER_RETRY, CORRECT_WITH_HINT, ASSISTED_DEMO, SKIPPED, UNATTEMPTED, UNFINISHED;
    public String wireValue() {return name().toLowerCase(Locale.ROOT);}
    public boolean resolved() {return this==CORRECT_FIRST || this==CORRECT_AFTER_RETRY || this==CORRECT_WITH_HINT || this==ASSISTED_DEMO;}
    public boolean terminal() {return resolved() || this==SKIPPED;}
}
