package edu.usm.ppdk.infrastructure.dao.po;

import java.time.Instant;

/** Use total for single-statement pagination. The LEFT JOIN sentinel permits null row fields on an empty page. */
public record StudentProfilePO(String id, String ownerTeacherId, String alias, String avatarKey,
                                Integer optionCount, Boolean soundEnabled, Boolean celebrationEnabled,
                                String rewardKind, Instant archivedAt, Long version, Instant createdAt,
                                Instant updatedAt, Long total) { }
