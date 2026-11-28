package edu.usm.ppdk.domain.identity.adapter.repository;

import edu.usm.ppdk.domain.identity.model.aggregate.BrowserSessionAggregate;
import java.util.Optional;

public interface IBrowserSessionRepository {
    Optional<BrowserSessionAggregate> findByCredentialHash(String hash);
    Optional<BrowserSessionAggregate> findByCredentialHashForUpdate(String hash);
    void insert(BrowserSessionAggregate session);
    void update(BrowserSessionAggregate session);
}
