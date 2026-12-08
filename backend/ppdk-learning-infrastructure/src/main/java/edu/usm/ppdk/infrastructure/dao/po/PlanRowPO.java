package edu.usm.ppdk.infrastructure.dao.po;

import java.time.Instant;

public record PlanRowPO(String planId, String studentId, long version, Instant createdAt, Instant updatedAt,
                        String revisionId, Long revisionNumber, Instant revisionCreatedAt,
                        Integer position, String activityId, Integer activityVersion) { }
