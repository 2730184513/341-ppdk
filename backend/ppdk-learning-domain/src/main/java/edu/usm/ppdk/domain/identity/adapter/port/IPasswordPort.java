package edu.usm.ppdk.domain.identity.adapter.port;

public interface IPasswordPort {
    String encodeSeed(String password);
    /** null hash 表示未知/禁用账户，仍执行同成本 dummy 验证但返回 false。 */
    boolean matches(String password, String encodedHash);
}
