# ppdk-learning-infrastructure 模块契约


实现领域 Repository / Port，处理存储和外部协议转换。


不定义领域不变量、对外 API 或 Case 流程。


允许适配器、DAO/PO、Gateway/DTO和技术配置；禁止把 PO、供应商 DTO 泄露到 Domain / API。



直接依赖和框架约束只由 [全局依赖规则](../docs/architecture/dependency-rules.md) 维护；修改引用时读取该表并核对实际 POM、源码和测试，不从示例推导依赖。


基础包由生成参数 package 决定。infrastructure/adapter/{repository,port}、dao/po、gateway/dto、config。仓储实现 XxxRepository；端口实现 XxxPort；DAO IXxxDao；PO XxxPO。


先确认领域接口；本地读写用 DAO，远程调用用 Gateway。XML 在 App 的 mybatis/mapper 资源目录；完整扫描和映射检查维护在持久化专题，当前 IIdentityDao 标记 @Mapper，DB 模式由 starter 扫描，identity_mapper.xml 位于 App；默认编译依赖 MyBatis core，不代表启用数据库。


在受控真实服务下验证 DAO 映射、适配器转换、并发和错误；App 健康检查不覆盖这些。 从根目录运行覆盖变更的 Maven 检查；当前身份 Repository/密码/凭据适配已实现；CredentialPortTest 固定哈希向量与实际 PG/HTTPS 覆盖相应转换，curriculum映射见B5说明；learning Context/Attempt/所属明细已由B6/B8接通；B14报告汇总/列表已接通并验证。


| 任务条件 | 目标 | 读取目的 | 停止条件 |
| --- | --- | --- | --- |
| 修改模块引用 | [全局依赖规则](../docs/architecture/dependency-rules.md) | 判断允许的直接依赖；不从示例推断 | 允许引用和版本归属明确 |
| 新增命名、注释或文本 | [开发约定](../docs/guides/conventions.md) | 核对语言、示例和占位处理 | 适用约定明确；不展开无关领域/部署文档 |
| 行为变化或准备验证 | [测试指南](../docs/guides/testing.md) | 选择有意义的最小检查范围 | 测试入口与集成限制明确 |
| 修改数据库或映射 | [持久化](../docs/infrastructure/persistence.md) | 查 DAO/PO、XML、扫描和映射条件 | 位置与检查明确，只沿相关连接/事务路由展开 |
| 修改 profiles 或启用服务 | [配置](../docs/infrastructure/configuration.md) | 核对本版依赖、Bean 和运行条件 | 所选服务条件明确，跳过其他能力 |
| 修改事务或并发 | [一致性](../docs/infrastructure/consistency.md) | 核对真实数据源和跨系统限制 | 保障、回滚与验证策略明确 |

已加载且仍有效的入口无需重复全文读取；文档已修改、事实冲突或问题未解决时再重读。按当前任务条件选行；问题、边界和验证入口明确后停止展开，仅在影响范围扩大时跟进相关链接。链接是导航，不是必须全部读取的清单。

## P0实现与历史切片导航

当前完整后端已实现并通过G7综合及B18实际复现/恢复验证；[交付入口](../docs/project/delivery.md)拥有最新状态。以下B编号的计数/阶段边界是该切片当时事实，不代表当前能力缺失。

从[后端开发入口](../docs/project/development-entry.md)选择当前任务，放置与装配见[backend-design](../docs/architecture/backend-design.md)。当前 TeacherAccountRepository、BrowserSessionRepository、CredentialPort、PasswordPort 与 IIdentityDao/PO 已实现；模型见[domain](../docs/domain/README.md)，不得把候选设计当已实现能力。

B4新增ActivityDefinitionCodec（严格JSON、NFC规范摘要、模型转换）与ContentResourceVerifier（真实classpath字节/hash/大小），此为B4当时边界，B5已注册实际内容数据库仓储。4项适配器测试及App完整素材测试校验它们。内容边界见 [curriculum](../docs/domain/contexts/curriculum.md)。

B5新增StudentProfileRepository（单statement所属分页）、ActivityVersionRepository（元数据/JSON完整性与不可变导入）、PlanRepository（原子修订）、3组DAO/XML/PO及显式OTHER JSONB绑定；真实PG校验见[G3](../docs/project/evidence/G3/README.md)。

B6新增LearningContextRepository、LearningBundlePort及Context DAO/PO/XML；保存规范prepare文本与完整JSONB快照，读取核对元数据/摘要，实际资源另行验证。 运行与恢复见[交接指南](../docs/guides/backend-learning-contexts.md)。

B8新增Attempt文档/仓储/查询适配、DAO/PO与共享LearningContextRecords，完成全表原子写读及实际结构化PG主键诊断分类。只有attempt_pkey可恢复；其他/子表23505不假装重放。单SQL明细恢复冻结数据与原结果，见[接收指南](../docs/guides/backend-attempt-ingestion.md)。

B11的LearningContextRepository使用既有RepositoryCalls三参数结构化诊断，Context PK和ACTIVE索引分别精确分类；其它23505完整回滚后返回内部错误。无新依赖/SQL迁移，见[生命周期](../docs/guides/backend-context-lifecycle.md)。

B13 RepositoryCalls补齐40003→UNAVAILABLE，与08类一样不自动重试；其它分类/结构化约束不变。10项真实PG/HTTPS重试/竞争测试及限制见[幂等恢复](../docs/guides/backend-idempotency-recovery.md)。

B14由独立ProgressQueryPort实现三种reporting端口，IProgressDao/PO/mapper单SQL聚合或分页；原明细仍委托AttemptRepository既有读取，AttemptRepository只实现IAttemptRepository。 见[报表指南](../docs/guides/backend-reporting.md)。

B15受控学生种子新增纯DTO/独立Case和种子仓储端口、聚合同定义比较、同ID插入等待/锁后核对与显式App装配；普通所属HTTP路径不变。214项完整真实构建通过，具体放置、事务/环境限制及证明范围见[受控种子](../docs/guides/backend-demo-seed.md)。

当前最终验证统一从[交付入口](../docs/project/delivery.md)读取：233项真实全量零跳过、117项默认通过/116条件跳过，21操作/11表/两验证器/三包52资源；新增内容实验不扩展生产题型，用户接受独立。
