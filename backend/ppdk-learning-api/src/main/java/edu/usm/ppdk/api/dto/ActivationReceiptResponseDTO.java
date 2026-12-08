package edu.usm.ppdk.api.dto;
import java.time.Instant;
import java.util.UUID;
public record ActivationReceiptResponseDTO(UUID contextId, String mode, Instant activatedAt, boolean replayed) { }
