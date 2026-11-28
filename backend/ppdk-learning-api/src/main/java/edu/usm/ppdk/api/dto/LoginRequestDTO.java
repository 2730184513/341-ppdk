package edu.usm.ppdk.api.dto;

public record LoginRequestDTO(String username, String password) {
    @Override public String toString() { return "LoginRequestDTO[redacted]"; }
}
