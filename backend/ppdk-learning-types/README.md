# ppdk-learning-types 模块契约


少量确实共享的类型、技术常量、枚举和异常。入选前证明跨模块需求、稳定语义与所有权；业务专属状态/模型留所属领域。


不负责业务规则、传输响应封装、数据库或框架配置。


允许纯 JDK 共享类型；禁止框架依赖、业务模块依赖和领域专属模型。



直接依赖和框架约束只由 [全局依赖规则](../docs/architecture/dependency-rules.md) 维护；修改引用时读取该表并核对实际 POM、源码和测试，不从示例推导依赖。


基础包由生成参数 package 决定。types/{common,enums,exception}；常量 UPPER_SNAKE_CASE。未引入固定 Constants/ResponseCode；当前共享失败基型为 BusinessException/StorageFailure，不含 HTTP 模型。


提取共享类型前核对业务归属；对应契约消费者一起验证，避免为复用小片段扩大公共 API。


新增类型在本模块 src/test/java 验证语义，并检查消费者；StudentId/TeacherId 和 BusinessException 的 2 项纯单元测试覆盖缺失身份与字段错误不可变性。 从根目录运行覆盖变更的 Maven 检查；仅新增实际跨层使用的身份/安全业务失败基型，不承载上下文状态。


| 任务条件 | 目标 | 读取目的 | 停止条件 |
| --- | --- | --- | --- |
| 修改模块引用 | [全局依赖规则](../docs/architecture/dependency-rules.md) | 判断允许的直接依赖；不从示例推断 | 允许引用和版本归属明确 |
| 新增命名、注释或文本 | [开发约定](../docs/guides/conventions.md) | 核对语言、示例和占位处理 | 适用约定明确；不展开无关领域/部署文档 |
| 行为变化或准备验证 | [测试指南](../docs/guides/testing.md) | 选择有意义的最小检查范围 | 测试入口与集成限制明确 |
| 新增模型或改变领域规则 | [领域入口](../docs/domain/README.md) | 选择 contexts 下相关模型，确认术语和责任 | 相关模型已读；当前空骨架不补造上下文 |

已加载且仍有效的入口无需重复全文读取；文档已修改、事实冲突或问题未解决时再重读。按当前任务条件选行；问题、边界和验证入口明确后停止展开，仅在影响范围扩大时跟进相关链接。链接是导航，不是必须全部读取的清单。

## P0实现与历史切片导航

当前完整后端已实现并通过G7综合及B18实际复现/恢复验证；[交付入口](../docs/project/delivery.md)拥有最新状态。以下B编号的计数/阶段边界是该切片当时事实，不代表当前能力缺失。

从[后端开发入口](../docs/project/development-entry.md)选择当前任务，放置与装配见[backend-design](../docs/architecture/backend-design.md)。当前共享实现为 StudentId、TeacherId、ContextId、BusinessException，后续按实际跨模块需求增补；模型见[domain](../docs/domain/README.md)，不得把候选设计当已实现能力。

当前最终验证统一从[交付入口](../docs/project/delivery.md)读取：233项真实全量零跳过、117项默认通过/116条件跳过，21操作/11表/两验证器/三包52资源；新增内容实验不扩展生产题型，用户接受独立。
