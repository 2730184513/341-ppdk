package edu.usm.ppdk.domain.identity.adapter.port;

/** Keep plaintext credentials in request memory. Return a null hash for an invalid credential shape. */
public interface ICredentialPort {
    String generate();
    String hash(String credential);
    boolean constantTimeMatches(String supplied, String expected);
}
