package edu.usm.ppdk.infrastructure.adapter.repository;

import edu.usm.ppdk.domain.identity.adapter.port.IStudentQueryPort;
import edu.usm.ppdk.domain.identity.adapter.repository.IStudentProfileRepository;
import edu.usm.ppdk.domain.identity.adapter.repository.IStudentSeedRepository;
import edu.usm.ppdk.domain.identity.model.aggregate.StudentProfileAggregate;
import edu.usm.ppdk.domain.identity.model.valobj.*;
import edu.usm.ppdk.infrastructure.dao.IStudentDao;
import edu.usm.ppdk.infrastructure.dao.RepositoryCalls;
import edu.usm.ppdk.infrastructure.dao.po.StudentProfilePO;
import edu.usm.ppdk.types.common.StudentId;
import edu.usm.ppdk.types.common.TeacherId;
import java.util.Optional;
import java.util.UUID;

public final class StudentProfileRepository implements IStudentProfileRepository, IStudentQueryPort, IStudentSeedRepository {
    private final IStudentDao dao;
    public StudentProfileRepository(IStudentDao dao) { this.dao = dao; }
    public Optional<StudentProfileAggregate> findOwnedForUpdate(TeacherId owner, StudentId id) {
        return Optional.ofNullable(RepositoryCalls.run(() -> dao.lockOwned(owner.value().toString(), id.value().toString()))).map(this::domain);
    }
    public Optional<OwnedStudentSnapshotVO> findOwned(TeacherId owner, StudentId id) {
        return Optional.ofNullable(RepositoryCalls.run(() -> dao.findOwned(owner.value().toString(), id.value().toString())))
                .map(this::domain).map(OwnedStudentSnapshotVO::from);
    }
    public StudentPageVO page(TeacherId owner, boolean includeArchived, int page, int pageSize) {
        var rows = RepositoryCalls.run(() -> dao.pageOwned(owner.value().toString(), includeArchived, pageSize, (long)page * pageSize));
        if (rows.isEmpty()) throw new IllegalStateException("Student page total row is missing");
        return new StudentPageVO(rows.stream().filter(p -> p.id() != null).map(this::domain).map(OwnedStudentSnapshotVO::from).toList(),
                page, pageSize, rows.getFirst().total());
    }
    public void insert(StudentProfileAggregate profile) {
        if (RepositoryCalls.run(() -> dao.insert(po(profile))) != 1) throw new IllegalStateException("Student insert failed");
    }
    public boolean updateExpectedVersion(StudentProfileAggregate profile, long expectedVersion) {
        return RepositoryCalls.run(() -> dao.updateExpected(po(profile), expectedVersion)) == 1;
    }
    public boolean ownerExists(TeacherId owner) {
        return RepositoryCalls.run(() -> dao.seedOwnerExists(owner.value().toString()));
    }
    public void insertIfAbsent(StudentProfileAggregate profile) {
        RepositoryCalls.run(() -> dao.insertSeedIfAbsent(po(profile)));
    }
    public Optional<StudentProfileAggregate> findByIdForUpdate(StudentId id) {
        return Optional.ofNullable(RepositoryCalls.run(() -> dao.lockSeedById(id.value().toString()))).map(this::domain);
    }
    private StudentProfileAggregate domain(StudentProfilePO p) {
        return new StudentProfileAggregate(new StudentId(UUID.fromString(p.id())), new TeacherId(UUID.fromString(p.ownerTeacherId())),
                p.alias(), AvatarKeyVO.valueOf(p.avatarKey()), new SupportSettingsVO(p.optionCount(), p.soundEnabled(),
                p.celebrationEnabled(), RewardKindVO.valueOf(p.rewardKind())), p.archivedAt(), p.version(), p.createdAt(), p.updatedAt());
    }
    private StudentProfilePO po(StudentProfileAggregate p) {
        return new StudentProfilePO(p.id().value().toString(), p.ownerTeacherId().value().toString(), p.alias(), p.avatarKey().name(),
                p.settings().optionCount(), p.settings().soundEnabled(), p.settings().celebrationEnabled(), p.settings().rewardKind().name(),
                p.archivedAt(), p.version(), p.createdAt(), p.updatedAt(), 0L);
    }
}
