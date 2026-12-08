package edu.usm.ppdk.domain.learning.adapter.repository;
import edu.usm.ppdk.domain.learning.model.aggregate.AttemptAggregate;
import edu.usm.ppdk.domain.learning.model.valobj.AttemptReferenceVO;
import java.util.*;
public interface IAttemptRepository {
    Optional<AttemptReferenceVO> reference(UUID id);
    Optional<AttemptAggregate> find(UUID id);
    void insert(AttemptAggregate attempt);
}
