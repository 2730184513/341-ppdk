package edu.usm.ppdk.api.dto;
import java.util.List;
import java.util.Map;
/** item联合形态只含wire值；可选字段缺省而非null，不暴露Domain对象。 */
public record ActivityDefinitionResponseDTO(String id, int version, String title, String type, int schemaVersion,
                                             String locale, int itemCount, String digest,
                                             List<Map<String,Object>> items, List<ResourceResponseDTO> resources) {
    public ActivityDefinitionResponseDTO { items = items.stream().map(Map::copyOf).toList(); resources = List.copyOf(resources); }
}
