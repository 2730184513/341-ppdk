package edu.usm.ppdk.infrastructure.dao.po;

public record ActivitySummaryPO(String activityId, int version, String type, int schemaVersion,
                                String locale, String title, int itemCount, String digest) { }
