package edu.usm.ppdk.cases.identity;
import edu.usm.ppdk.api.dto.*;
import java.util.UUID;
public interface IStudentCase {
    StudentResponseDTO create(CallerSecurityDTO caller, StudentCreateRequestDTO request);
    StudentResponseDTO read(CallerSecurityDTO caller, UUID studentId);
    StudentResponseDTO update(CallerSecurityDTO caller, UUID studentId, long expectedVersion, StudentPatchRequestDTO request);
    StudentPageResponseDTO list(CallerSecurityDTO caller, boolean includeArchived, int page, int pageSize);
}
