package edu.usm.ppdk.domain.curriculum.adapter.port;

import edu.usm.ppdk.domain.curriculum.model.aggregate.ActivityVersionAggregate;

public interface IContentDefinitionPort {
    ActivityVersionAggregate decodeAndVerify(String definition);
}
