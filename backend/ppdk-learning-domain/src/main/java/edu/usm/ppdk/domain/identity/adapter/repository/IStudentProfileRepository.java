package edu.usm.ppdk.domain.identity.adapter.repository;

import edu.usm.ppdk.domain.identity.model.aggregate.StudentProfileAggregate;
import edu.usm.ppdk.types.common.StudentId;
import edu.usm.ppdk.types.common.TeacherId;

import java.util.Optional;

/** 写操作由外层事务持有 Session 锁后获取学生行锁；此接口不创建事务。 */
public interface IStudentProfileRepository {
    Optional<StudentProfileAggregate> findOwnedForUpdate(TeacherId owner, StudentId id);

    void insert(StudentProfileAggregate profile);

    /** 返回 false 表示期望版本未命中，禁止盲覆盖。 */
    boolean updateExpectedVersion(StudentProfileAggregate profile, long expectedVersion);
}
