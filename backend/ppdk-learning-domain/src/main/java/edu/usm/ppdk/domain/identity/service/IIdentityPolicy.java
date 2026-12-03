package edu.usm.ppdk.domain.identity.service;

import edu.usm.ppdk.domain.identity.model.valobj.OwnedStudentSnapshotVO;
import edu.usm.ppdk.domain.identity.model.valobj.StudentPageVO;
import edu.usm.ppdk.types.common.StudentId;
import edu.usm.ppdk.types.common.TeacherId;

public interface IIdentityPolicy {
    OwnedStudentSnapshotVO requireOwnedStudent(TeacherId owner, StudentId id, boolean forUpdate);
    StudentPageVO listOwned(TeacherId owner, boolean includeArchived, int page, int pageSize);
}
