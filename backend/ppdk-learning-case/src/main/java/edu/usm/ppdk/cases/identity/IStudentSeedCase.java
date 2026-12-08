package edu.usm.ppdk.cases.identity;

import edu.usm.ppdk.api.dto.StudentSeedRequestDTO;
import java.util.List;

public interface IStudentSeedCase {
    int seedStudents(List<StudentSeedRequestDTO> students, boolean dryRun);
}
