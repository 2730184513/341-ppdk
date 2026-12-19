package edu.usm.ppdk.api.dto;
/** 仅供入口选择201/200，不能整体作为HTTP响应。 */
public record PrepareContextResultDTO(ContextInfoResponseDTO context, boolean created) { }
