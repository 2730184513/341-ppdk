package edu.usm.ppdk.api.dto;
public record CountsResponseDTO(long plannedItems,long firstSubmitted,long firstCorrectUnassisted,long resolvedItems,long hintedItems,
                                 long demonstratedItems,long skippedItems,long unattemptedItems,long unfinishedItems,long replayCount) { }
