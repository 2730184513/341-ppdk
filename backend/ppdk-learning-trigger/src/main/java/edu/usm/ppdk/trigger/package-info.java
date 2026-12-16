/**
 * PPDK Learning 协议触发层根包。
 * 当前仅提供 HTTP/JSON 接口入口（{@code trigger.http}），负责传输安全、输入校验、限流与 Problem JSON 映射，
 * 并将所有业务执行委托给 Case 层。
 */
package edu.usm.ppdk.trigger;
