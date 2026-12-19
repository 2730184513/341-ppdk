package edu.usm.ppdk.api.dto;

/** null只表示字段未提供；显式JSON null由HTTP入口拒绝。 */
public record StudentPatchRequestDTO(String alias, String avatarKey, SupportSettingsDTO settings, Boolean archived) { }
