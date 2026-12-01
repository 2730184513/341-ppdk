package edu.usm.ppdk.domain.curriculum.adapter.repository;

import edu.usm.ppdk.domain.curriculum.model.aggregate.ActivityVersionAggregate;
import edu.usm.ppdk.domain.curriculum.model.valobj.ActivityKeyVO;
import java.util.List;
import java.util.Optional;

/** Read activity versions here. The infrastructure import flow inserts seed versions and detects conflicts. */
public interface IActivityVersionRepository {
    Optional<ActivityVersionAggregate> findByKey(ActivityKeyVO key);
    List<ActivityVersionAggregate> findAll();
}
