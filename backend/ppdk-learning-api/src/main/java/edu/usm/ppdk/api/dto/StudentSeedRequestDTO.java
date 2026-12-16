package edu.usm.ppdk.api.dto;

import java.util.UUID;

/** 本地演示种子输入；没有对应HTTP路由。 */
public record StudentSeedRequestDTO(UUID id, UUID ownerTeacherId, String alias, String avatarKey,
                                    SupportSettingsDTO settings, boolean archived, long version) { }
