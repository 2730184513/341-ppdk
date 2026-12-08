package edu.usm.ppdk.domain.learning.model.valobj;
import edu.usm.ppdk.types.common.ContextId;
import edu.usm.ppdk.types.common.StudentId;
import edu.usm.ppdk.types.common.TeacherId;
public record ContextReferenceVO(ContextId id, TeacherId ownerTeacherId, StudentId studentId) { }
