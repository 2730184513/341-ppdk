package edu.usm.ppdk.domain.curriculum.adapter.repository;

import edu.usm.ppdk.domain.curriculum.model.aggregate.ActivityVersionAggregate;
import java.time.Instant;

/** Use this repository only from the controlled seed case. Read business content through the read-only repository. */
public interface IActivityImportRepository {
    void insertImmutable(ActivityVersionAggregate activity, Instant now);
}
