package edu.usm.ppdk.infrastructure.adapter.repository;

import edu.usm.ppdk.domain.curriculum.model.valobj.ActivityKeyVO;
import edu.usm.ppdk.domain.identity.model.valobj.RewardKindVO;
import edu.usm.ppdk.domain.learning.adapter.port.ILearningBundlePort;
import edu.usm.ppdk.domain.learning.model.aggregate.AttemptAggregate;
import edu.usm.ppdk.domain.learning.model.entity.AttemptEnvelopeEntity;
import edu.usm.ppdk.domain.learning.model.entity.ItemEvidenceEntity;
import edu.usm.ppdk.domain.learning.model.valobj.*;
import edu.usm.ppdk.infrastructure.adapter.port.AttemptDocumentPort;
import edu.usm.ppdk.infrastructure.dao.IAttemptDao;
import edu.usm.ppdk.infrastructure.dao.po.ItemResultPO;
import edu.usm.ppdk.types.common.ContextId;
import edu.usm.ppdk.types.common.StudentId;
import edu.usm.ppdk.types.common.TeacherId;
import org.junit.jupiter.api.Test;
import java.lang.reflect.Proxy;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.*;

/** Verifies BE-08: AttemptRepository.insert uses single-statement batch insertItems instead of N per-row insertItem calls. */
class AttemptRepositoryBatchInsertTest {
    @Test void insertsAllItemResultsInOneBatchStatement() {
        var calls = new ArrayList<String>();
        var batchSizes = new ArrayList<Integer>();
        var dao = (IAttemptDao) Proxy.newProxyInstance(IAttemptDao.class.getClassLoader(), new Class<?>[]{IAttemptDao.class},
                (proxy, method, args) -> {
                    calls.add(method.getName());
                    return switch (method.getName()) {
                        case "insert", "insertReward" -> 1;
                        case "insertItems" -> {
                            @SuppressWarnings("unchecked")
                            var rows = (List<ItemResultPO>) args[0];
                            batchSizes.add(rows.size());
                            yield rows.size();
                        }
                        default -> throw new UnsupportedOperationException("Unexpected DAO call: " + method.getName());
                    };
                });
        var documents = new AttemptDocumentPort();
        var repo = new AttemptRepository(dao, documents, (ILearningBundlePort) Proxy.newProxyInstance(
                ILearningBundlePort.class.getClassLoader(), new Class<?>[]{ILearningBundlePort.class},
                (p, m, a) -> { throw new UnsupportedOperationException(); }));

        Instant t0 = Instant.parse("2026-12-01T10:00:00Z");
        Instant t1 = t0.plusSeconds(15);
        var items = List.of(
                new ItemEvidenceEntity("item-1", true, 5000, List.of(new EvidenceEventVO(1, EvidenceKindVO.ANSWER, new SelectAnswerVO("c1")))),
                new ItemEvidenceEntity("item-2", true, 5000, List.of(new EvidenceEventVO(1, EvidenceKindVO.ANSWER, new SelectAnswerVO("c2")))),
                new ItemEvidenceEntity("item-3", true, 5000, List.of(new EvidenceEventVO(1, EvidenceKindVO.ANSWER, new SelectAnswerVO("c3")))));
        var envelope = new AttemptEnvelopeEntity(UUID.randomUUID(), new ContextId(UUID.randomUUID()),
                new ActivityKeyVO("everyday-communication", 1), 1, UUID.randomUUID(), t0, t1, 15000, EndReasonVO.FINISHED, items);
        var outcomes = List.of(
                new ItemOutcomeVO("item-1", OutcomeKindVO.CORRECT_FIRST, true, true, false, false, 0, 5000),
                new ItemOutcomeVO("item-2", OutcomeKindVO.CORRECT_FIRST, true, true, false, false, 0, 5000),
                new ItemOutcomeVO("item-3", OutcomeKindVO.CORRECT_FIRST, true, true, false, false, 0, 5000));
        var counts = new CountsVO(3, 3, 3, 3, 0, 0, 0, 0, 0, 0);
        var validated = new ValidatedAttemptVO(envelope, outcomes, counts, AttemptStateVO.COMPLETED, RewardKindVO.STAR);
        var aggregate = new AttemptAggregate(new TeacherId(UUID.randomUUID()), new StudentId(UUID.randomUUID()),
                validated, documents.canonicalize(envelope), t1.plusSeconds(1));

        repo.insert(aggregate);

        assertEquals(List.of("insert", "insertItems", "insertReward"), calls);
        assertEquals(List.of(3), batchSizes);
    }
}
