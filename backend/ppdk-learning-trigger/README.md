# ppdk-learning-trigger 模块契约


HTTP、MQ、Job、RPC 协议适配：输入格式、路由、参数与响应转换，统一委托 Case。


不直接调用 Domain / Infrastructure，不访问 DAO，不复制领域规则与编排。


允许协议入口和 Case 委托；禁止业务流程与存储实现。mq/rpc/job 空包不等于接入服务。



直接依赖和框架约束只由 [全局依赖规则](../docs/architecture/dependency-rules.md) 维护；修改引用时读取该表并核对实际 POM、源码和测试，不从示例推导依赖。


基础包由生成参数 package 决定。trigger/{http,mq,job,rpc}；HTTP 示例 XxxController。其他协议命名按已有包例和实际依赖核对；不恢复 listener 或 trigger/application 旧结构。


新增协议先核对客户端依赖、启用条件、扫描和配置；复用 Case。校验依赖不能因示例注解而假定存在。


本模块 src/test/java 验证输入/响应转换、错误和 Case 委托；真实 MQ/RPC/调度另行验证。 从根目录运行覆盖变更的 Maven 检查；当前四个认证路由、Spring Security/CSRF、严格 JSON 和 Problem 已通过真实 HTTPS 与 Apifox 验证；B5新增7个已验证入口，其他业务仍待后续。


| 任务条件 | 目标 | 读取目的 | 停止条件 |
| --- | --- | --- | --- |
| 修改模块引用 | [全局依赖规则](../docs/architecture/dependency-rules.md) | 判断允许的直接依赖；不从示例推断 | 允许引用和版本归属明确 |
| 新增命名、注释或文本 | [开发约定](../docs/guides/conventions.md) | 核对语言、示例和占位处理 | 适用约定明确；不展开无关领域/部署文档 |
| 行为变化或准备验证 | [测试指南](../docs/guides/testing.md) | 选择有意义的最小检查范围 | 测试入口与集成限制明确 |
| 改变对外行为 | [当前规格与本次变更](../openspec/README.md) | 找到相关 specs 与活动 changes，确认行为和范围 | 只读相关能力；不存在规范时记录缺口，不把模板当规格 |
| 修改线程池或异步执行 | [执行](../docs/infrastructure/execution.md) | 查执行器、异常和生命周期 | 执行/失败/关闭要求明确 |

已加载且仍有效的入口无需重复全文读取；文档已修改、事实冲突或问题未解决时再重读。按当前任务条件选行；问题、边界和验证入口明确后停止展开，仅在影响范围扩大时跟进相关链接。链接是导航，不是必须全部读取的清单。

## P0实现与历史切片导航

当前完整后端已实现并通过G7综合及B18实际复现/恢复验证；[交付入口](../docs/project/delivery.md)拥有最新状态。以下B编号的计数/阶段边界是该切片当时事实，不代表当前能力缺失。

从[后端开发入口](../docs/project/development-entry.md)选择当前任务，放置与装配见[backend-design](../docs/architecture/backend-design.md)。当前 IdentityController 只委托 IIdentityCase；安全过滤器只查询 Case 的早期视图，不能替代事务内授权；模型见[domain](../docs/domain/README.md)，不得把候选设计当已实现能力。

B5新增StudentController和CurriculumController共7操作；HttpInputs处理UUID/query/ETag和严格JSON形状，业务仍委托Case。缺If-Match428/格式坏400/字段非法422；仅已实现操作通过验证，学生PATCH待B10。

B6新增LearningContextController五操作；严格UUID/整数/digest/body形状，prepare201/200、activate不轮换Cookie；当前16操作已实现，Apifox状态以目标清单为准。 运行与恢复见[交接指南](../docs/guides/backend-learning-contexts.md)。

B8新增AttemptController PUT/GET两操作，累计18操作实现。ApiInputFilter显式严格UTF-8后解析JSON，拒绝UTF-16/32自动探测、坏编码和重复键；合法UTF-8 BOM可接收但规范原文无BOM。无前端/UI E2E，见[接收指南](../docs/guides/backend-attempt-ingestion.md)。

B10增加PATCH /students/{studentId}，解析严格部分字段/完整settings/If-Match，返回当前ETag；领域不变量仍由Case/Domain处理。见[生命周期](../docs/guides/backend-profile-lifecycle.md)。

B14新增ReportingController两GET，HttpInputs.instant仅处理时区/日期词法与支持精度，Case/Domain继续拥有范围/所属/比率，Trigger不访问DAO。 见[报表指南](../docs/guides/backend-reporting.md)。

当前最终验证统一从[交付入口](../docs/project/delivery.md)读取：233项真实全量零跳过、117项默认通过/116条件跳过，21操作/11表/两验证器/三包52资源；新增内容实验不扩展生产题型，用户接受独立。
