# ppdk-learning-api 模块契约


提供外部接口、请求/响应 DTO、Response 与错误契约，API 不是执行步骤。


不实现业务、协议入口、领域模型或持久化。


允许无框架契约与数据结构；禁止框架注解、领域对象、PO 或供应商 DTO 作为对外字段。



直接依赖和框架约束只由 [全局依赖规则](../docs/architecture/dependency-rules.md) 维护；修改引用时读取该表并核对实际 POM、源码和测试，不从示例推导依赖。


基础包由生成参数 package 决定。api/{dto,response,error}；XxxRequestDTO / XxxResponseDTO。根 api 可放对外接口，父级组织包不堆放 DTO。未预设 Response 类或固定状态码。


改变字段先确认兼容性和当前行为规格；Case 转换 API 与领域数据，Trigger 适配协议，Infrastructure 转换 PO/外部 DTO。


检查消费者和契约转换；新增测试依赖仅放使用模块，不能借 App test scope。 从根目录运行覆盖变更的 Maven 检查；当前认证 DTO 在真实认证契约测试中验证；不把内部 CallerSecurityDTO/IdentityResultDTO 整体序列化到 HTTP。


| 任务条件 | 目标 | 读取目的 | 停止条件 |
| --- | --- | --- | --- |
| 修改模块引用 | [全局依赖规则](../docs/architecture/dependency-rules.md) | 判断允许的直接依赖；不从示例推断 | 允许引用和版本归属明确 |
| 新增命名、注释或文本 | [开发约定](../docs/guides/conventions.md) | 核对语言、示例和占位处理 | 适用约定明确；不展开无关领域/部署文档 |
| 行为变化或准备验证 | [测试指南](../docs/guides/testing.md) | 选择有意义的最小检查范围 | 测试入口与集成限制明确 |
| 改变对外行为 | [当前规格与本次变更](../openspec/README.md) | 找到相关 specs 与活动 changes，确认行为和范围 | 只读相关能力；不存在规范时记录缺口，不把模板当规格 |

已加载且仍有效的入口无需重复全文读取；文档已修改、事实冲突或问题未解决时再重读。按当前任务条件选行；问题、边界和验证入口明确后停止展开，仅在影响范围扩大时跟进相关链接。链接是导航，不是必须全部读取的清单。

## P0实现与历史切片导航

当前完整后端已实现并通过G7综合及B18实际复现/恢复验证；[交付入口](../docs/project/delivery.md)拥有最新状态。以下B编号的计数/阶段边界是该切片当时事实，不代表当前能力缺失。

从[后端开发入口](../docs/project/development-entry.md)选择当前任务，放置与装配见[backend-design](../docs/architecture/backend-design.md)。当前已实现 LoginRequestDTO、SessionResponseDTO 及内部安全/seed 材料 DTO；模型见[domain](../docs/domain/README.md)，不得把候选设计当已实现能力。

B5新增学生/分页/设置/安排/内容DTO；联合题目字段以只含wire值的Map表达可选字段，Case完成转换，不传Domain聚合或PO。实际响应schema由Apifox和HTTP测试核对。

B6新增PrepareContextRequestDTO、ContextInfoResponseDTO、LearningBundleResponseDTO与ActivationReceiptResponseDTO；PrepareContextResultDTO仅供入口选择201/200，不整体序列化。 运行与恢复见[交接指南](../docs/guides/backend-learning-contexts.md)。

B8新增收据/Counts/ItemOutcome/明细DTO；AttemptDocumentRequestDTO仅内部载体，不把document字段加入HTTP body。完整evidence以只含JDK wire值的Map传输，Case/文档端口转换，无供应商节点或Domain对象泄漏。见[接收指南](../docs/guides/backend-attempt-ingestion.md)。

B10新增StudentPatchRequestDTO；nullable只供Case表示未提供，显式JSON null由HTTP入口拒绝。settings提供时为完整值。见[生命周期](../docs/guides/backend-profile-lifecycle.md)。

B14新增ReportFilterRequestDTO、SummaryResponseDTO、AttemptListItemResponseDTO和AttemptPageResponseDTO，无框架/Domain引用；对应既有剩余两操作合约。 见[报表指南](../docs/guides/backend-reporting.md)。

B15受控学生种子新增纯DTO/独立Case和种子仓储端口、聚合同定义比较、同ID插入等待/锁后核对与显式App装配；普通所属HTTP路径不变。214项完整真实构建通过，具体放置、事务/环境限制及证明范围见[受控种子](../docs/guides/backend-demo-seed.md)。

当前最终验证统一从[交付入口](../docs/project/delivery.md)读取：233项真实全量零跳过、117项默认通过/116条件跳过，21操作/11表/两验证器/三包52资源；新增内容实验不扩展生产题型，用户接受独立。
