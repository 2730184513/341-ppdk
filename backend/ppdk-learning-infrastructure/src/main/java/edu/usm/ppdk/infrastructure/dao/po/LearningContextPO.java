package edu.usm.ppdk.infrastructure.dao.po;
import java.time.Instant;
public record LearningContextPO(String id, String ownerTeacherId, String studentId, String planId, String planRevisionId,
                                 long profileVersion, String status, String deviceId, String preparePayload, String bundleJson,
                                 String bundleDigest, Instant createdAt, Instant activatedAt, Instant closedAt) { }
