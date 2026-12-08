package edu.usm.ppdk.api.dto;
public record ActivitySummaryResponseDTO(String id, int version, String title, String type,
                                          int schemaVersion, String locale, int itemCount, String digest) { }
