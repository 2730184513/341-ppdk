package edu.usm.ppdk.domain.identity.adapter.port;

/** 明文只在请求内存中使用；hash 对无效的凭据形状返回 null。 */
public interface ICredentialPort {
    String generate();
    String hash(String credential);
    boolean constantTimeMatches(String supplied, String expected);
}
