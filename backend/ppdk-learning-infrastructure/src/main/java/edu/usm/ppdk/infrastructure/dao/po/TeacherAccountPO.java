package edu.usm.ppdk.infrastructure.dao.po;

public record TeacherAccountPO(String id, String username, String passwordHash, boolean enabled) {
    @Override public String toString() { return "TeacherAccountPO[id=" + id + "]"; }
}
