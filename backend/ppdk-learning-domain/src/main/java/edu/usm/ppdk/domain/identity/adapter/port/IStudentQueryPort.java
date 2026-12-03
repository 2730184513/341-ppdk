package edu.usm.ppdk.domain.identity.adapter.port;

import edu.usm.ppdk.domain.identity.model.valobj.OwnedStudentSnapshotVO;
import edu.usm.ppdk.domain.identity.model.valobj.StudentPageVO;
import edu.usm.ppdk.types.common.StudentId;
import edu.usm.ppdk.types.common.TeacherId;
import java.util.Optional;

public interface IStudentQueryPort {
    Optional<OwnedStudentSnapshotVO> findOwned(TeacherId owner, StudentId id);
    StudentPageVO page(TeacherId owner, boolean includeArchived, int page, int pageSize);
}
