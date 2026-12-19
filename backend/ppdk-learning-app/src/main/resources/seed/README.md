# 模拟身份种子

[返回App](../../../../README.md) · [受控运行与不覆盖规则](../../../../../docs/guides/backend-demo-seed.md)

identity.json与docs/testing/fixtures/identity-seed.json保持逐字节一致，只含模拟ID／别名、设置及密码环境变量名，不含密码值。显式种子入口加载2名教师／20名模拟学生，分别由对应Case与数据库门禁控制；普通启动不开启。

R3头像只允许AVATAR_1／AVATAR_2。与V6迁移一致，原AVATAR_3的六个学生定义只改为AVATAR_1；其余头像和全部稳定ID、owner、别名、设置、归档、version不变。当前字节身份及逐ID映射见docs/project/evidence/r3-provider/seed-correction.json；历史准备清单和旧验证报告不重写为新身份。

App负责读取资源／命令开关并委托Case。不在Flyway迁移里写入种子或秘密，不通过重种覆盖既有真实学习历史。
