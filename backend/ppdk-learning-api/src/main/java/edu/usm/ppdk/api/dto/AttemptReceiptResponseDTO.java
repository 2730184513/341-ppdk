package edu.usm.ppdk.api.dto;
import java.time.Instant;
import java.util.UUID;
public record AttemptReceiptResponseDTO(UUID attemptId,UUID contextId,UUID studentId,String state,Instant receivedAt,
                                         CountsResponseDTO counts,String rewardKind,boolean replayed) { }
