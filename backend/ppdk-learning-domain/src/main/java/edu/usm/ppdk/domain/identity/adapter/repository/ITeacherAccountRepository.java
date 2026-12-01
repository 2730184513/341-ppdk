package edu.usm.ppdk.domain.identity.adapter.repository;

import edu.usm.ppdk.domain.identity.model.entity.TeacherAccountEntity;
import edu.usm.ppdk.domain.identity.model.valobj.UsernameVO;
import java.time.Instant;
import java.util.Optional;

public interface ITeacherAccountRepository {
    Optional<TeacherAccountEntity> findByUsername(UsernameVO username);
    void insertSeed(TeacherAccountEntity account, Instant createdAt);
}
