package edu.usm.ppdk.infrastructure.dao.po;

import java.time.Instant;

public record ActivityVersionPO(String activityId, int version, String type, int schemaVersion, String locale,
                                 String title, int itemCount, String definitionJson, String digest, Instant createdAt) { }
