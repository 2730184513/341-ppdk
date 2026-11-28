package edu.usm.ppdk.api.dto;

import java.util.UUID;

public record TeacherSeedRequestDTO(UUID id, String username, String password) {
    @Override public String toString() { return "TeacherSeedRequestDTO[id=" + id + "]"; }
}
