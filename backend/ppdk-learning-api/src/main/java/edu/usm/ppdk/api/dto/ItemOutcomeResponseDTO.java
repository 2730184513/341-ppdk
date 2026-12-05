package edu.usm.ppdk.api.dto;
public record ItemOutcomeResponseDTO(String itemId,String outcome,boolean firstSubmitted,boolean firstCorrectUnassisted,
                                      boolean hinted,boolean demonstrated,int replayCount,long activeMs) { }
