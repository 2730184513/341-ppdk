package edu.usm.ppdk.domain.identity;

import edu.usm.ppdk.domain.identity.adapter.repository.IStudentProfileRepository;
import edu.usm.ppdk.domain.identity.model.aggregate.StudentProfileAggregate;
import edu.usm.ppdk.domain.identity.model.valobj.AvatarKeyVO;
import edu.usm.ppdk.domain.identity.model.valobj.RewardKindVO;
import edu.usm.ppdk.domain.identity.model.valobj.StudentPatchVO;
import edu.usm.ppdk.domain.identity.model.valobj.SupportSettingsVO;
import edu.usm.ppdk.domain.identity.service.impl.StudentServiceImpl;
import edu.usm.ppdk.types.common.StudentId;
import edu.usm.ppdk.types.common.TeacherId;
import edu.usm.ppdk.types.exception.BusinessException;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class StudentServiceTest {
    private final Instant now = Instant.parse("2026-10-15T00:00:00Z");
    private final TeacherId owner = new TeacherId(UUID.fromString("eceefd47-6cdf-5c63-b615-9380a7ac8207"));
    private final StudentId id = new StudentId(UUID.fromString("b6982d87-3191-5d32-94b9-6c8733e1955e"));
    private final SupportSettingsVO settings = new SupportSettingsVO(3, false, false, RewardKindVO.STAR);

    @Test
    void createsUsingInjectedServerClockAndRejectsInvalidDraftBeforeStorage() {
        var repo = new RepositoryDouble();
        var service = new StudentServiceImpl(repo, Clock.fixed(now, ZoneOffset.UTC));
        assertThrows(BusinessException.class, () -> service.create(id, owner, " ", AvatarKeyVO.AVATAR_1, settings));
        assertEquals(0, repo.inserts);
        var created = service.create(id, owner, "Demo", AvatarKeyVO.AVATAR_1, settings);
        assertEquals(now, created.createdAt());
        assertEquals(1, repo.inserts);
        assertSame(created, repo.current);
    }

    @Test
    void noOpDoesNotWriteAndRealEditUsesExpectedVersionAndClock() {
        var repo = repository();
        var service = new StudentServiceImpl(repo, Clock.fixed(now.plusSeconds(10), ZoneOffset.UTC));
        service.edit(owner, id, 1, new StudentPatchVO("Demo", null, null, null));
        assertEquals(0, repo.updates);
        var edited = service.edit(owner, id, 1, new StudentPatchVO("New", null, null, null));
        assertEquals(1, repo.updates);
        assertEquals(1, repo.lastExpectedVersion);
        assertEquals(now.plusSeconds(10), edited.updatedAt());
        assertEquals(2, edited.version());
    }

    @Test
    void cannotReadOrMutateAnotherOwnersProfileEvenIfAdapterReturnsIt() {
        var repo = repository();
        var service = new StudentServiceImpl(repo, Clock.fixed(now, ZoneOffset.UTC));
        var other = new TeacherId(UUID.fromString("dcac4a62-75c7-546c-baad-911b8ede23e0"));
        var error = assertThrows(BusinessException.class,
                () -> service.edit(other, id, 1, new StudentPatchVO("Other", null, null, null)));
        assertEquals("RESOURCE_NOT_FOUND", error.code());
        assertEquals(0, repo.updates);
        assertEquals("Demo", repo.current.alias());
    }

    @Test
    void missingAndVersionConflictingStorageNeverReturnSuccess() {
        var repo = new RepositoryDouble();
        var service = new StudentServiceImpl(repo, Clock.fixed(now, ZoneOffset.UTC));
        assertEquals("RESOURCE_NOT_FOUND", assertThrows(BusinessException.class,
                () -> service.edit(owner, id, 1, new StudentPatchVO("New", null, null, null))).code());
        repo.current = repository().current;
        repo.rejectUpdate = true;
        assertEquals("VERSION_MISMATCH", assertThrows(BusinessException.class,
                () -> service.edit(owner, id, 1, new StudentPatchVO("New", null, null, null))).code());
        assertEquals("Demo", repo.current.alias());
    }

    @Test
    void truncatesSubMillisecondInstantsAndToleratesRoundedStorageTimestampOnEdit() {
        var repo = new RepositoryDouble();
        var subMillis = Instant.parse("2026-10-15T00:00:00.123900Z");
        var created = new StudentServiceImpl(repo, Clock.fixed(subMillis, ZoneOffset.UTC))
                .create(id, owner, "SubMillis", AvatarKeyVO.AVATAR_1, settings);
        assertEquals(Instant.parse("2026-10-15T00:00:00.123Z"), created.createdAt());
        assertEquals(Instant.parse("2026-10-15T00:00:00.123Z"), created.updatedAt());
        // Simulate legacy PostgreSQL timestamptz(3) upward rounding ahead of next clock tick
        repo.current = StudentProfileAggregate.create(id, owner, "SubMillis", AvatarKeyVO.AVATAR_1, settings,
                Instant.parse("2026-10-15T00:00:00.124Z"));
        var edited = new StudentServiceImpl(repo, Clock.fixed(Instant.parse("2026-10-15T00:00:00.123950Z"), ZoneOffset.UTC))
                .edit(owner, id, 1, new StudentPatchVO("Updated", null, null, null));
        assertEquals(Instant.parse("2026-10-15T00:00:00.124Z"), edited.updatedAt());
        assertEquals(2, edited.version());
    }

    private RepositoryDouble repository() {
        var repository = new RepositoryDouble();
        repository.current = StudentProfileAggregate.create(id, owner, "Demo", AvatarKeyVO.AVATAR_1, settings, now);
        return repository;
    }

    /** 明确的单元边界替身，不声称数据库锁、事务或持久化已验证。 */
    private static class RepositoryDouble implements IStudentProfileRepository {
        private StudentProfileAggregate current;
        private int inserts;
        private int updates;
        private long lastExpectedVersion;
        private boolean rejectUpdate;

        public Optional<StudentProfileAggregate> findOwnedForUpdate(TeacherId owner, StudentId id) {
            return Optional.ofNullable(current);
        }

        public void insert(StudentProfileAggregate profile) {
            inserts++;
            current = profile;
        }

        public boolean updateExpectedVersion(StudentProfileAggregate profile, long expectedVersion) {
            updates++;
            lastExpectedVersion = expectedVersion;
            if (rejectUpdate) return false;
            current = profile;
            return true;
        }
    }
}
