package edu.usm.ppdk.api.dto;
import java.time.Instant;
public record ReportFilterRequestDTO(Instant from,Instant to,String activityId) { }
