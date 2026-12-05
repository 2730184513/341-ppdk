package edu.usm.ppdk.domain.reporting.model.valobj;
import edu.usm.ppdk.domain.learning.model.aggregate.*;
/** Read-only projection from one SQL snapshot. Keep context and attempt writes in their own aggregates. */
public record AttemptDetailVO(AttemptAggregate attempt,LearningContextAggregate context) { }
