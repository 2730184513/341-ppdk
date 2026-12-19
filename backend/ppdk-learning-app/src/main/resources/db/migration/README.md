# 数据库迁移入口

[返回App模块](../../../../../README.md)

`V1__initialize_schema.sql`仅用SELECT 1建立迁移历史，不创建业务表。真实业务DDL在领域／切片设计明确后以V2及后续迁移增加。Flyway只在Maven persistence依赖和Spring db配置共同启用时工作；不得修改已应用迁移或使用clean恢复问题。

PostgreSQL配置、UUID/JSONB/时间映射及验证边界见项目docs/infrastructure/persistence.md。

V2__identity_and_sessions.sql 创建 teacher、student_profile、browser_session。已在独立 IT 库由 Flyway 执行且真实约束测试通过；Context 外键按设计留至 V4。V2 已执行，不得重写；缺口通过后继迁移修正。种子、密码和业务记录不写在 schema 迁移中。

V6__retire_avatar_3.sql 仅将档案与Context显示快照的AVATAR_3改为AVATAR_1，并同步内外bundleDigest。V1～V5原字节不变；Attempt／ItemResult／RewardGrant、主键关系、profile版本和Context生命周期不变。仅由运行负责人在备份、停止写入后执行；说明与验证入口见docs/guides/backend-context-teacher-help.md。本次源代码交付不表示已应用迁移。
