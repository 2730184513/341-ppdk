package edu.usm.ppdk.api.dto;
import java.util.List;
public record AttemptPageResponseDTO(List<AttemptListItemResponseDTO> items,int page,int pageSize,long total) {
    public AttemptPageResponseDTO {items=List.copyOf(items);}
}
