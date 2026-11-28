package edu.usm.ppdk.infrastructure.adapter.repository;

import edu.usm.ppdk.domain.identity.adapter.repository.ITeacherAccountRepository;
import edu.usm.ppdk.domain.identity.model.entity.TeacherAccountEntity;
import edu.usm.ppdk.domain.identity.model.valobj.UsernameVO;
import edu.usm.ppdk.infrastructure.dao.IIdentityDao;
import edu.usm.ppdk.infrastructure.dao.RepositoryCalls;
import edu.usm.ppdk.infrastructure.dao.po.TeacherAccountPO;
import edu.usm.ppdk.types.common.TeacherId;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

public final class TeacherAccountRepository implements ITeacherAccountRepository {
    private final IIdentityDao dao;
    public TeacherAccountRepository(IIdentityDao dao) { this.dao = dao; }

    public Optional<TeacherAccountEntity> findByUsername(UsernameVO username) {
        // PostgreSQL text cannot store NUL, so this input cannot identify a stored account. Still run dummy password verification.
        if (username.value().indexOf('\0') >= 0) return Optional.empty();
        return Optional.ofNullable(RepositoryCalls.run(() -> dao.findTeacher(username.value())))
                .map(p -> new TeacherAccountEntity(new TeacherId(UUID.fromString(p.id())), new UsernameVO(p.username()), p.passwordHash(), p.enabled()));
    }

    public void insertSeed(TeacherAccountEntity account, Instant createdAt) {
        RepositoryCalls.run(() -> dao.insertTeacher(new TeacherAccountPO(account.id().value().toString(),
                account.username().value(), account.passwordHash(), account.enabled()), createdAt));
    }
}
