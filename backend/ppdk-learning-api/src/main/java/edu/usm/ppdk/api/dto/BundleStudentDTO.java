package edu.usm.ppdk.api.dto;
import java.util.UUID;
public record BundleStudentDTO(UUID id, String alias, String avatarKey, UUID ownerTeacherId) { }
