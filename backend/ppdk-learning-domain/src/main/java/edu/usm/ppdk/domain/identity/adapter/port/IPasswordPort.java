package edu.usm.ppdk.domain.identity.adapter.port;

public interface IPasswordPort {
    String encodeSeed(String password);
    /** For a missing hash on an unknown or disabled account, run the same-cost dummy verification and return false. */
    boolean matches(String password, String encodedHash);
}
