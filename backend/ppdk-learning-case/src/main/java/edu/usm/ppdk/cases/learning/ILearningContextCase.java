package edu.usm.ppdk.cases.learning;
import edu.usm.ppdk.api.dto.*;
import java.util.UUID;
public interface ILearningContextCase {
    PrepareContextResultDTO prepare(CallerSecurityDTO caller, PrepareContextRequestDTO request);
    ContextInfoResponseDTO read(CallerSecurityDTO caller, UUID id);
    LearningBundleResponseDTO bundle(CallerSecurityDTO caller, UUID id);
    ActivationReceiptResponseDTO activate(CallerSecurityDTO caller, UUID id, String digest);
    ContextInfoResponseDTO close(CallerSecurityDTO caller, UUID id);
}
