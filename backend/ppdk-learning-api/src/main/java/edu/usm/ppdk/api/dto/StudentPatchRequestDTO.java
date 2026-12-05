package edu.usm.ppdk.api.dto;

/** A null field here means it was omitted. HTTP input rejects explicit JSON null. */
public record StudentPatchRequestDTO(String alias, String avatarKey, SupportSettingsDTO settings, Boolean archived) { }
