# ppdk-learning-case 模块契约


用例编排、跨域协作、结果封装与用例事务边界。


不实现领域核心规则、DAO/外部 SDK 或协议路由。


允许组合 Domain 服务、Repository/Port 接口及 API DTO / Response；禁止直接使用基础设施实现或注入别域仓储代替跨域协作。



直接依赖和框架约束只由 [全局依赖规则](../docs/architecture/dependency-rules.md) 维护；修改引用时读取该表并核对实际 POM、源码和测试，不从示例推导依赖。


基础包由生成参数 package 决定。Java 使用 cases（case 为保留字）。cases/<业务域> 放 IXxxCase，impl 放 XxxCaseImpl；不加 CaseService 后缀。简单流程可直接使用 API DTO，无需额外公开输入输出模型。复杂流程才按需加 node/factory 和内部 Context。


入口统一委托 Case，规则归 Domain。实现可用 @Service 或 App @Bean，避免重复注册。事务管理器和回滚按真实数据源设计，具体限制由一致性专题维护。


本模块 src/test/java 用替身测试顺序、失败、幂等和事务结果；新增测试依赖显式声明。 从根目录运行覆盖变更的 Maven 检查；当前 IdentityCaseImpl 在真实 PG/HTTPS 测试中验证事务、轮换、撤销及锁后重读；学生/内容/安排Case也已在B5实现并验证。


| 任务条件 | 目标 | 读取目的 | 停止条件 |
| --- | --- | --- | --- |
| 修改模块引用 | [全局依赖规则](../docs/architecture/dependency-rules.md) | 判断允许的直接依赖；不从示例推断 | 允许引用和版本归属明确 |
| 新增命名、注释或文本 | [开发约定](../docs/guides/conventions.md) | 核对语言、示例和占位处理 | 适用约定明确；不展开无关领域/部署文档 |
| 行为变化或准备验证 | [测试指南](../docs/guides/testing.md) | 选择有意义的最小检查范围 | 测试入口与集成限制明确 |
| 改变对外行为 | [当前规格与本次变更](../openspec/README.md) | 找到相关 specs 与活动 changes，确认行为和范围 | 只读相关能力；不存在规范时记录缺口，不把模板当规格 |
| 新增模型或改变领域规则 | [领域入口](../docs/domain/README.md) | 选择 contexts 下相关模型，确认术语和责任 | 相关模型已读；不从模板占位补造上下文 |
| 修改事务或并发 | [一致性](../docs/infrastructure/consistency.md) | 核对真实数据源和跨系统限制 | 保障、回滚与验证策略明确 |

已加载且仍有效的入口无需重复全文读取；文档已修改、事实冲突或问题未解决时再重读。按当前任务条件选行；问题、边界和验证入口明确后停止展开，仅在影响范围扩大时跟进相关链接。链接是导航，不是必须全部读取的清单。

## P0实现与历史切片导航

当前完整后端已实现并通过G7综合及B18实际复现/恢复验证；[交付入口](../docs/project/delivery.md)拥有最新状态。以下B编号的计数/阶段边界是该切片当时事实，不代表当前能力缺失。

从[后端开发入口](../docs/project/development-entry.md)选择当前任务，放置与装配见[backend-design](../docs/architecture/backend-design.md)。当前 IdentityCaseImpl 实现认证与显式教师 seed；每次调用拥有完整 READ_COMMITTED 事务，已识别暂态存储失败完整回滚后最多再试两次；模型见[domain](../docs/domain/README.md)，不得把候选设计当已实现能力。

B5新增StudentCaseImpl、CurriculumCaseImpl、CurriculumSeedCaseImpl与CaseTransactions/TeacherCaseSupport。Session锁后重新授权，curriculum经IIdentityPolicy读/锁学生，成功才touch；受控种子整批TX。详细边界见[运行指南](../docs/guides/backend-students-curriculum.md)。

B6新增LearningContextCaseImpl编排prepare/read/bundle/activate/close，Session→Student→Context锁序；跨学生ID冲突回滚后新TX重读原对象。ActivityViews统一目录与bundle wire转换。 运行与恢复见[交接指南](../docs/guides/backend-learning-contexts.md)。

B8新增AttemptCaseImpl与ReportingCaseImpl；已有ID按原对象锁/授权后比较，父锁后二查或真正主键冲突都完整回滚后新TX重读。Teacher明细调用本域IProgressQueryPort单SQL投影；LearningViews/AttemptViews统一转换。见[接收指南](../docs/guides/backend-attempt-ingestion.md)。

B10的StudentCaseImpl.update在TeacherCaseSupport完整事务内转StudentPatchVO并调用既有IStudentService.edit，复用锁/期望版本/no-op语义；见[生命周期](../docs/guides/backend-profile-lifecycle.md)。

B11复核现有LearningContextCase与AttemptCase完整锁/授权/恢复语义，未增加Case编排；实际两种close-upload顺序及会话失效/同ACTIVE恢复已验证，见[生命周期](../docs/guides/backend-context-lifecycle.md)。

B13以实际事务xid和故障验证现有CaseTransactions三次上限、完整回滚/新事务及AttemptCase主键恢复重新授权；没有新增重试编排或异步补偿，见[幂等恢复](../docs/guides/backend-idempotency-recovery.md)。

B14 ReportingCaseImpl补summary/list，复用TeacherCaseSupport、IIdentityPolicy和IProgressQueryPort；Clock生成查询时刻，domain派生比率，Case转DTO。 见[报表指南](../docs/guides/backend-reporting.md)。

B15受控学生种子新增纯DTO/独立Case和种子仓储端口、聚合同定义比较、同ID插入等待/锁后核对与显式App装配；普通所属HTTP路径不变。214项完整真实构建通过，具体放置、事务/环境限制及证明范围见[受控种子](../docs/guides/backend-demo-seed.md)。

当前最终验证统一从[交付入口](../docs/project/delivery.md)读取：233项真实全量零跳过、117项默认通过/116条件跳过，21操作/11表/两验证器/三包52资源；新增内容实验不扩展生产题型，用户接受独立。
