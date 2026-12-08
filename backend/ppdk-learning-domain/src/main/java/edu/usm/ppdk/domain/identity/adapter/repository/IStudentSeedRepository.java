package edu.usm.ppdk.domain.identity.adapter.repository;

import edu.usm.ppdk.domain.identity.model.aggregate.StudentProfileAggregate;
import edu.usm.ppdk.types.common.StudentId;
import edu.usm.ppdk.types.common.TeacherId;
import java.util.Optional;

/** Use only for controlled seeding. Normal use cases must query by owner, and the calling case owns the transaction. */
public interface IStudentSeedRepository {
    boolean ownerExists(TeacherId owner);
    void insertIfAbsent(StudentProfileAggregate profile);
    Optional<StudentProfileAggregate> findByIdForUpdate(StudentId id);
}
