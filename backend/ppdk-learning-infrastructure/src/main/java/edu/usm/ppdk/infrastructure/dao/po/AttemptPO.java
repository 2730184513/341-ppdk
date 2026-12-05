package edu.usm.ppdk.infrastructure.dao.po;
import java.time.Instant;
public record AttemptPO(String id,String contextId,String studentId,String ownerTeacherId,String activityId,int activityVersion,
                         String deviceId,int payloadVersion,Instant startedAt,Instant endedAt,Instant receivedAt,long activeMs,String endReason,String state,
                         String canonicalPayload,String payloadHash,String evidenceJson,String countsJson,String rewardKind,String itemsJson,String contextJson) { }
