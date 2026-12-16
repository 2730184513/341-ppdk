package edu.usm.ppdk.domain.identity.adapter.repository;

import edu.usm.ppdk.domain.identity.model.aggregate.StudentProfileAggregate;
import edu.usm.ppdk.types.common.StudentId;
import edu.usm.ppdk.types.common.TeacherId;
import java.util.Optional;

/** 仅受控种子使用；不向普通用例开放无owner查询，事务由外层Case持有。 */
public interface IStudentSeedRepository {
    boolean ownerExists(TeacherId owner);
    void insertIfAbsent(StudentProfileAggregate profile);
    Optional<StudentProfileAggregate> findByIdForUpdate(StudentId id);
}
