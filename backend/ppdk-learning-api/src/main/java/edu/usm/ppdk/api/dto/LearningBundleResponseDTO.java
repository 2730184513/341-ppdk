package edu.usm.ppdk.api.dto;
import java.util.List;
import java.util.UUID;
public record LearningBundleResponseDTO(UUID contextId, int bundleVersion, String bundleDigest, BundleStudentDTO student,
                                        SupportSettingsDTO settings, UUID planRevisionId, List<ActivityDefinitionResponseDTO> activities) {
    public LearningBundleResponseDTO { activities=List.copyOf(activities); }
}
