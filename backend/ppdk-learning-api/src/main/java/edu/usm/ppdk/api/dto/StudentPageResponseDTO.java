package edu.usm.ppdk.api.dto;
import java.util.List;
public record StudentPageResponseDTO(List<StudentResponseDTO> items, int page, int pageSize, long total) {
    public StudentPageResponseDTO { items = List.copyOf(items); }
}
