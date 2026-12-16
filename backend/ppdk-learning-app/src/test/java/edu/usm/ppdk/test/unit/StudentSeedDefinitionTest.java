package edu.usm.ppdk.test.unit;

import edu.usm.ppdk.api.dto.StudentSeedRequestDTO;
import edu.usm.ppdk.cases.common.CaseTransactions;
import edu.usm.ppdk.cases.identity.impl.StudentSeedCaseImpl;
import edu.usm.ppdk.domain.identity.adapter.repository.IStudentSeedRepository;
import edu.usm.ppdk.domain.identity.model.aggregate.StudentProfileAggregate;
import edu.usm.ppdk.types.common.StudentId;
import edu.usm.ppdk.types.common.TeacherId;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.TransactionStatus;
import org.springframework.transaction.support.SimpleTransactionStatus;
import tools.jackson.databind.json.JsonMapper;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** 实际打包资源经生产Case解码；内存仓储与空事务不能替代真实PG种子验证。 */
class StudentSeedDefinitionTest {
    @Test void packagedAndIndependentDefinitionsDecodeAndReseedWithoutReplacingProfiles() throws Exception {
        var loader = getClass().getClassLoader();
        byte[] packaged;
        byte[] independent;
        try (var input = loader.getResourceAsStream("seed/identity.json")) {
            assertNotNull(input);
            packaged = input.readAllBytes();
        }
        try (var input = loader.getResourceAsStream("evidence-fixtures/identity-seed.json")) {
            assertNotNull(input);
            independent = input.readAllBytes();
        }
        assertArrayEquals(independent, packaged);
        var json = JsonMapper.builder().build();
        var document = json.readValue(packaged, Map.class);
        var definitions = ((List<?>)document.get("students")).stream()
                .map(value -> json.convertValue(value, StudentSeedRequestDTO.class)).toList();
        assertEquals(20, definitions.size());
        assertEquals(20, definitions.stream().map(StudentSeedRequestDTO::id).distinct().count());
        assertEquals(2, definitions.stream().filter(StudentSeedRequestDTO::archived).count());
        var repository = new MemorySeeds();
        var manager = new PlatformTransactionManager() {
            public TransactionStatus getTransaction(TransactionDefinition definition) { return new SimpleTransactionStatus(); }
            public void commit(TransactionStatus status) { }
            public void rollback(TransactionStatus status) { }
        };
        var cases = new StudentSeedCaseImpl(new CaseTransactions(manager), repository,
                Clock.fixed(Instant.parse("2026-11-12T00:00:00Z"), ZoneOffset.UTC));
        assertEquals(20, cases.seedStudents(definitions, true));
        assertTrue(repository.profiles.isEmpty());
        assertEquals(20, cases.seedStudents(definitions, false));
        assertEquals(13, definitions.stream().filter(value -> "AVATAR_1".equals(value.avatarKey())).count());
        assertEquals(7, definitions.stream().filter(value -> "AVATAR_2".equals(value.avatarKey())).count());
        var first = new HashMap<>(repository.profiles);
        assertEquals(20, cases.seedStudents(definitions, false));
        assertEquals(20, cases.seedStudents(definitions, true));
        assertEquals(first, repository.profiles);
        for (var definition : definitions) {
            var profile = repository.profiles.get(new StudentId(definition.id()));
            assertEquals(definition.ownerTeacherId(), profile.ownerTeacherId().value());
            assertEquals(definition.avatarKey(), profile.avatarKey().name());
            assertEquals(definition.alias(), profile.alias());
            assertEquals(definition.version(), profile.version());
            assertEquals(definition.archived(), profile.archivedAt() != null);
            assertEquals(definition.settings().optionCount(), profile.settings().optionCount());
            assertEquals(definition.settings().soundEnabled(), profile.settings().soundEnabled());
            assertEquals(definition.settings().celebrationEnabled(), profile.settings().celebrationEnabled());
            assertEquals(definition.settings().rewardKind(), profile.settings().rewardKind().name());
        }
    }
    private static final class MemorySeeds implements IStudentSeedRepository {
        private final Map<StudentId, StudentProfileAggregate> profiles = new HashMap<>();
        public boolean ownerExists(TeacherId owner) { return true; }
        public void insertIfAbsent(StudentProfileAggregate profile) { profiles.putIfAbsent(profile.id(), profile); }
        public Optional<StudentProfileAggregate> findByIdForUpdate(StudentId id) { return Optional.ofNullable(profiles.get(id)); }
    }
}
