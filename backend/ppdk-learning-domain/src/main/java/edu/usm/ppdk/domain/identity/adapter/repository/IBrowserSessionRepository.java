package edu.usm.ppdk.domain.identity.adapter.repository;

import edu.usm.ppdk.domain.identity.model.aggregate.BrowserSessionAggregate;
import edu.usm.ppdk.types.common.ContextId;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

public interface IBrowserSessionRepository {
    Optional<BrowserSessionAggregate> findByCredentialHash(String hash);
    Optional<BrowserSessionAggregate> findByCredentialHashForUpdate(String hash);
    void insert(BrowserSessionAggregate session);
    void update(BrowserSessionAggregate session);
    void touchIfStale(UUID id, Instant lastSeenAt, Instant staleBefore);
    int revokeActiveLearnerSessions(ContextId contextId, Instant revokedAt);
    int deleteExpiredOrRevokedBefore(Instant now, Instant cutoff, int limit);
}
