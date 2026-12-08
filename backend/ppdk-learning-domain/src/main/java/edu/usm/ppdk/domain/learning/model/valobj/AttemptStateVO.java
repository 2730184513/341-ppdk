package edu.usm.ppdk.domain.learning.model.valobj;
import java.util.Locale;
public enum AttemptStateVO {
    COMPLETED, FINISHED_WITH_SKIPS, ENDED_EARLY;
    public String wireValue() {return name().toLowerCase(Locale.ROOT);}
}
