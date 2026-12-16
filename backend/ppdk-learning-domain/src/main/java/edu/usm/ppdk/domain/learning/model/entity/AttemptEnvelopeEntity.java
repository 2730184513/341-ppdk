package edu.usm.ppdk.domain.learning.model.entity;
import edu.usm.ppdk.domain.curriculum.model.valobj.ActivityKeyVO;
import edu.usm.ppdk.domain.learning.model.valobj.*;
import edu.usm.ppdk.types.common.ContextId;
import java.time.Instant;
import java.util.*;

/** 客户端冻结终态证据；不包含客户端分数、奖励或服务器接收时间。 */
public record AttemptEnvelopeEntity(UUID attemptId,ContextId contextId,ActivityKeyVO activity,int payloadVersion,UUID deviceId,
                                     Instant startedAt,Instant endedAt,long activeMs,EndReasonVO endReason,List<ItemEvidenceEntity> items) {
    public AttemptEnvelopeEntity {
        Objects.requireNonNull(attemptId);Objects.requireNonNull(contextId);Objects.requireNonNull(activity);Objects.requireNonNull(deviceId);Objects.requireNonNull(endReason);
        if(payloadVersion<1)throw EvidenceRules.invalid("payloadVersion","A positive payload version is required");
        startedAt=EvidenceRules.timestamp(startedAt,"startedAt");endedAt=EvidenceRules.timestamp(endedAt,"endedAt");
        // 挂钟可逆序；耗时由独立activeMs及题目之和验证，不从日期差推断。
        activeMs=EvidenceRules.duration(activeMs,"activeMs");items=EvidenceRules.copy(items,1,20,"items");
    }
}
