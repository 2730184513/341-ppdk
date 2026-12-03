package edu.usm.ppdk.api.dto;
import java.util.UUID;
public record StudentResponseDTO(UUID id, UUID ownerTeacherId, String alias, String avatarKey,
                                 SupportSettingsDTO settings, boolean archived, long version) { }
