package edu.usm.ppdk.domain.learning.model.valobj;
import edu.usm.ppdk.types.common.*;
import java.util.UUID;
public record AttemptReferenceVO(UUID id,ContextId contextId,StudentId studentId,TeacherId ownerTeacherId) { }
