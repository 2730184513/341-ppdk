package edu.usm.ppdk.api.dto;
import java.util.List;
import java.util.Map;
/** The item union contains only wire values. Optional fields are omitted when absent, and domain objects are never exposed. */
public record ActivityDefinitionResponseDTO(String id, int version, String title, String type, int schemaVersion,
                                             String locale, int itemCount, String digest,
                                             List<Map<String,Object>> items, List<ResourceResponseDTO> resources) {
    public ActivityDefinitionResponseDTO { items = items.stream().map(Map::copyOf).toList(); resources = List.copyOf(resources); }
}
