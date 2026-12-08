package edu.usm.ppdk.api.dto;

import java.util.UUID;

/** Input for the local demo seed command. There is no HTTP route for it. */
public record StudentSeedRequestDTO(UUID id, UUID ownerTeacherId, String alias, String avatarKey,
                                    SupportSettingsDTO settings, boolean archived, long version) { }
