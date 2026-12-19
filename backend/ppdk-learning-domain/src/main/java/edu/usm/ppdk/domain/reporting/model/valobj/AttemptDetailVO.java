package edu.usm.ppdk.domain.reporting.model.valobj;
import edu.usm.ppdk.domain.learning.model.aggregate.*;
/** 单次SQL快照的只读投影，不把Context与Attempt合成可写聚合。 */
public record AttemptDetailVO(AttemptAggregate attempt,LearningContextAggregate context) { }
