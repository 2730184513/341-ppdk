package edu.usm.ppdk.domain.identity;

import edu.usm.ppdk.domain.identity.model.aggregate.StudentProfileAggregate;
import edu.usm.ppdk.domain.identity.model.valobj.AvatarKeyVO;
import edu.usm.ppdk.domain.identity.model.valobj.RewardKindVO;
import edu.usm.ppdk.domain.identity.model.valobj.StudentPatchVO;
import edu.usm.ppdk.domain.identity.model.valobj.SupportSettingsVO;
import edu.usm.ppdk.types.common.StudentId;
import edu.usm.ppdk.types.common.TeacherId;
import edu.usm.ppdk.types.exception.BusinessException;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class StudentProfileTest {
    private final Clock clock = Clock.fixed(Instant.parse("2026-10-15T00:00:00Z"), ZoneOffset.UTC);
    private final Instant now = clock.instant();
    private final TeacherId owner = new TeacherId(UUID.fromString("eceefd47-6cdf-5c63-b615-9380a7ac8207"));
    private final StudentId id = new StudentId(UUID.fromString("b6982d87-3191-5d32-94b9-6c8733e1955e"));
    private final SupportSettingsVO settings = new SupportSettingsVO(3, false, false, RewardKindVO.STAR);

    private StudentProfileAggregate profile(String alias) {
        return StudentProfileAggregate.create(id, owner, alias, AvatarKeyVO.AVATAR_1, settings, now);
    }

    @Test
    void acceptsFortyUnicodeCodePointsAndTrimsAlias() {
        String forty = "\uD83D\uDE42".repeat(40);
        var student = profile("  " + forty + "  ");
        assertEquals(forty, student.alias());
        assertEquals(1, student.version());
        assertEquals(now, student.createdAt());
        assertEquals(now, student.updatedAt());
        assertFalse(student.archived());
        assertEquals(owner, student.ownerTeacherId());
        assertEquals(id, student.id());
    }

    @Test
    void rejectsEmptyAndOverlongAliasesWithoutChangingExistingObject() {
        for (String invalid : new String[]{"  ", "\u3000", " \u3000\t ", "a".repeat(41), "\uD83D\uDE42".repeat(41)}) {
            assertCode("VALIDATION_FAILED", () -> profile(invalid));
        }
        var student = profile("Demo");
        assertCode("VALIDATION_FAILED", () -> student.edit(1, new StudentPatchVO(" ", null, null, null), now));
        assertCode("VALIDATION_FAILED", () -> student.edit(1, new StudentPatchVO("\u3000", null, null, null), now));
        assertEquals("Demo", student.alias());
        assertEquals(1, student.version());
    }

    @Test
    void stripsUnicodeWhitespaceNormalizesNfcAndClampsClockSkewOnEdit() {
        var student = profile("\u3000  Cafe\u0301  \u3000");
        assertEquals("Café", student.alias());
        var display = new edu.usm.ppdk.domain.learning.model.valobj.StudentDisplayVO(
                id, student.alias(), student.avatarKey(), owner);
        assertEquals(student.alias(), display.alias());
        var skewed = student.edit(1, new StudentPatchVO("Renamed", null, null, null), now.minusMillis(2));
        assertEquals(now, skewed.updatedAt());
        assertEquals(2, skewed.version());
    }

    @Test
    void creationRequiresCompleteValuesAndRejectsInvalidAvatars() {
        assertCode("VALIDATION_FAILED", () -> profile(null));
        assertCode("VALIDATION_FAILED", () -> StudentProfileAggregate.create(id, owner, "Demo", null, settings, now));
        assertCode("VALIDATION_FAILED", () -> StudentProfileAggregate.create(id, owner, "Demo", AvatarKeyVO.AVATAR_1, null, now));
        assertThrows(IllegalArgumentException.class, () -> AvatarKeyVO.valueOf("AVATAR_4"));
    }

    @Test
    void staleVersionIsRejectedEvenForSameValueOrRepeatedArchive() {
        var student = profile("Demo");
        assertCode("VERSION_MISMATCH", () -> student.edit(0, new StudentPatchVO("Demo", null, null, null), now));
        var archived = student.edit(1, new StudentPatchVO(null, null, null, true), now.plusSeconds(1));
        assertCode("VERSION_MISMATCH", () -> archived.edit(1, new StudentPatchVO(null, null, null, true), now));
    }

    @Test
    void sameValueDoesNotIncrementAndRealEditReturnsNewVersion() {
        var student = profile("Demo");
        assertSame(student, student.edit(1, new StudentPatchVO("  Demo  ", AvatarKeyVO.AVATAR_1, settings, null), now.plusSeconds(5)));
        var changed = student.edit(1, new StudentPatchVO("New alias", AvatarKeyVO.AVATAR_2, null, null), now.plusSeconds(10));
        assertEquals(2, changed.version());
        assertEquals(now.plusSeconds(10), changed.updatedAt());
        assertEquals(now, changed.createdAt());
        assertEquals("Demo", student.alias());
        assertEquals("New alias", changed.alias());
        assertEquals(id, changed.id());
        assertEquals(owner, changed.ownerTeacherId());
    }

    @Test
    void settingsAreReplacedAsAWholeAndStayInTheirLegalRange() {
        assertCode("VALIDATION_FAILED", () -> new SupportSettingsVO(1, false, false, RewardKindVO.STAR));
        assertCode("VALIDATION_FAILED", () -> new SupportSettingsVO(4, false, false, RewardKindVO.STAR));
        assertCode("VALIDATION_FAILED", () -> new SupportSettingsVO(3, false, false, null));
        var replacement = new SupportSettingsVO(2, true, true, RewardKindVO.LEAF);
        var changed = profile("Demo").edit(1, new StudentPatchVO(null, null, replacement, null), now);
        assertEquals(replacement, changed.settings());
        assertEquals(2, changed.version());
    }

    @Test
    void archiveIsIrreversibleAndOnlyCurrentVersionReplayIsANoOp() {
        var archived = profile("Demo").edit(1, new StudentPatchVO(null, null, null, true), now.plusSeconds(1));
        assertTrue(archived.archived());
        assertEquals(now.plusSeconds(1), archived.archivedAt());
        assertSame(archived, archived.edit(2, new StudentPatchVO(null, null, null, true), now.plusSeconds(5)));
        assertCode("STUDENT_ARCHIVED", () -> archived.edit(2, new StudentPatchVO("Demo", null, null, null), now));
        assertCode("VALIDATION_FAILED", () -> archived.edit(2, new StudentPatchVO(null, null, null, false), now));
    }

    @Test
    void rejectsEmptyPatchAndDoesNotLoseOtherChangesWhenArchiving() {
        assertCode("VALIDATION_FAILED", () -> new StudentPatchVO(null, null, null, null));
        var result = profile("Demo").edit(1, new StudentPatchVO("Renamed", null, null, true), now.plusSeconds(1));
        assertEquals("Renamed", result.alias());
        assertTrue(result.archived());
        assertEquals(2, result.version());
    }

    private void assertCode(String code, Runnable action) {
        assertEquals(code, assertThrows(BusinessException.class, action::run).code());
    }
}
