package edu.usm.ppdk.infrastructure.dao.po;
public record ItemResultPO(String attemptId,String itemId,int position,boolean visited,String outcome,boolean firstSubmitted,
                            boolean firstCorrectUnassisted,boolean hinted,boolean demonstrated,int replayCount,long activeMs,String evidenceJson) { }
