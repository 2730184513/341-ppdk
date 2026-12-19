# ppdk-learning-domain 模块契约


维护模型、不变量、领域服务及 Repository / Port 接口。


不承载协议适配、Case 跨域编排、持久化实现或 Spring 装配。


允许纯 Java 领域对象与接口；禁止 API DTO、Spring、MyBatis、DAO/PO 和具体供应商 SDK。Repository 管本地数据；Port 隔离外部系统及其 DTO。



直接依赖和框架约束只由 [全局依赖规则](../docs/architecture/dependency-rules.md) 维护；修改引用时读取该表并核对实际 POM、源码和测试，不从示例推导依赖。


基础包由生成参数 package 决定。domain/<业务域>/adapter/{repository,port}、model/{aggregate,entity,valobj}、service/impl。IXxxService / XxxServiceImpl、IXxxRepository、IXxxPort；XxxEntity、XxxAggregate、XxxVO、XxxCommandEntity。命令实体放 entity，不另设默认 command 层。


原 xxx/yyy 占位已移至工作区 trash files/b2-domain-placeholders；当前 identity 档案基础已实现。真实模型先更新 docs/domain；服务用构造器接收接口，Bean 由 App 装配。跨域协作经 Case 的领域服务/端口，不注入别域仓储。


本模块 src/test/java 测模型和服务合法/非法状态；领域单元测试不需要 Spring。 从根目录运行覆盖变更的 Maven 检查；当前 StudentProfileTest/StudentServiceTest 共 12 项纯单元测试，不使用 Spring；真实持久化/授权集成由 B3/B5 验证。


| 任务条件 | 目标 | 读取目的 | 停止条件 |
| --- | --- | --- | --- |
| 修改模块引用 | [全局依赖规则](../docs/architecture/dependency-rules.md) | 判断允许的直接依赖；不从示例推断 | 允许引用和版本归属明确 |
| 新增命名、注释或文本 | [开发约定](../docs/guides/conventions.md) | 核对语言、示例和占位处理 | 适用约定明确；不展开无关领域/部署文档 |
| 行为变化或准备验证 | [测试指南](../docs/guides/testing.md) | 选择有意义的最小检查范围 | 测试入口与集成限制明确 |
| 新增模型或改变领域规则 | [领域入口](../docs/domain/README.md) | 选择 contexts 下相关模型，确认术语和责任 | 相关模型已读；不从模板占位补造上下文 |

已加载且仍有效的入口无需重复全文读取；文档已修改、事实冲突或问题未解决时再重读。按当前任务条件选行；问题、边界和验证入口明确后停止展开，仅在影响范围扩大时跟进相关链接。链接是导航，不是必须全部读取的清单。

## P0实现与历史切片导航

当前完整后端已实现并通过G7综合及B18实际复现/恢复验证；[交付入口](../docs/project/delivery.md)拥有最新状态。以下B编号的计数/阶段边界是该切片当时事实，不代表当前能力缺失。

从[后端开发入口](../docs/project/development-entry.md)选择当前任务，放置与装配见[backend-design](../docs/architecture/backend-design.md)。当前已实现 identity 的档案/账户/会话、认证/会话/档案服务及仓储协议；B4新增 curriculum 不可变内容模型、选项派生与只读仓储协议。B5已补安排服务；learning已有B6 Context与B7纯规则，Attempt存储/奖励/报告现已实现并验证。模型见[domain](../docs/domain/README.md)，不得把候选设计当已实现能力。

B4内容模型入口为 [curriculum](../docs/domain/contexts/curriculum.md)；ActivityVersionTest包含8项有意义的不变量/失败测试，不依赖JSON库或Spring。

B5新增IIdentityPolicy/OwnedStudentSnapshotVO、学生查询端口、LearningPlanAggregate/PlanRevisionEntity和CurriculumServiceImpl；后继Case经只读公开服务协作，不跨域注入仓储。LearningPlanTest新增6项纯规则测试；运行边界见[学生/内容/安排指南](../docs/guides/backend-students-curriculum.md)。

B6新增learning的冻结bundle/prepare命令/Context状态聚合及公开服务，curriculum提供可执行安排快照，identity提供同事务会话降权；仍无框架依赖。 运行与恢复见[交接指南](../docs/guides/backend-learning-contexts.md)。

B7新增learning终态Envelope/Item/Event/Answer值、七类通用Outcome/Counts/State/ValidatedAttempt、IEvidenceValidationService与精确版本Registry，SELECT_ONE纯策略已完成16项领域测试；不持久化或发奖，无新框架依赖。见[证据重放指南](../docs/guides/backend-evidence-validation.md)。

B8新增AttemptAggregate/规范文档端口/AttemptService与Context上传策略，仍仅JDK/Types；reporting新增单SQL明细只读投影端口。旧结果读取不调用事件验证器，实际奖励由外层Case同TX保存成员。见[接收指南](../docs/guides/backend-attempt-ingestion.md)。

B10将既有学生编辑/不可逆归档模型接入真实HTTP，没有变更Domain规则；145项全量构建含实际xmin/no-op、UPDATE故障及版本竞争验证，见[生命周期](../docs/guides/backend-profile-lifecycle.md)。

B12新增OrderStepsEvidenceValidator与十二项纯测试，沿用通用完整执行/Counts/资格服务；两个精确format并存，未知版本不回退。ORDER仍三卡、披露后只重听/完成/跳过，见[排序证据](../docs/guides/backend-order-evidence.md)。

B14新增纯reporting过滤/投影/精确比率与6项规则测试；Domain仍无JSON/SQL/Spring。 见[报表指南](../docs/guides/backend-reporting.md)。

B15受控学生种子新增纯DTO/独立Case和种子仓储端口、聚合同定义比较、同ID插入等待/锁后核对与显式App装配；普通所属HTTP路径不变。214项完整真实构建通过，具体放置、事务/环境限制及证明范围见[受控种子](../docs/guides/backend-demo-seed.md)。

B17新增测试专用同型新包/第三精确版本策略，233项完整构建零跳过（117无DB/116实际PGHTTPS）、同包92步348断言与原生快照通过。生产两题型/payload1/三包52资源及全部生产文件未改；边界及实际证据见[扩展实验](../docs/guides/backend-extension-experiment.md)。

当前最终验证统一从[交付入口](../docs/project/delivery.md)读取：233项真实全量零跳过、117项默认通过/116条件跳过，21操作/11表/两验证器/三包52资源；新增内容实验不扩展生产题型，用户接受独立。
