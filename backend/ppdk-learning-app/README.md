# ppdk-learning-app 模块契约


启动、依赖装配、资源、可执行打包与部署入口。


不编排业务、不实现领域规则或仓储。


允许 Application、config、运行资源和启动测试；禁止重复业务入口与隐藏环境配置。



直接依赖和框架约束只由 [全局依赖规则](../docs/architecture/dependency-rules.md) 维护；修改引用时读取该表并核对实际 POM、源码和测试，不从示例推导依赖。


基础包由生成参数 package 决定。基础包下 Application.java 已存在；config 放装配，如 DomainConfiguration。领域服务构造器接收接口，由 App @Bean 注入实现；Case 可用 @Service 或 @Bean，避免重复 Bean 注册。组件置于基础包子包或显式扫描/注册。


application.yml 管通用参数，dev/prod 管环境，db 管可选PostgreSQL；运行配置与技术设计分离。Mapper 资源位于 src/main/resources/mybatis/mapper。只 App 打包 target/app.jar；Dockerfile/build.sh为保留但未验证的可选镜像构建入口；PostgreSQL操作维护在docs/dev-ops/README.md。调度/异步按需明确启用，不由空包或执行器配置自动启用。


ApiTest检查无外部服务health和执行器；DatabaseConnectionTest仅在SERVICE_DB_IT=true时显式检查PostgreSQL及Flyway历史。mvn verify和mvn -Ppersistence verify默认不证明数据库。 从根目录运行覆盖变更的 Maven 检查；IdentitySchemaTest 已在真实隔离 PG 验证 V2 约束/期望版本；AuthenticationHttpTest 以真实 HTTPS/PG 验证认证链路、锁、回滚及错误；不将 schema 测试本身视为认证通过。


| 任务条件 | 目标 | 读取目的 | 停止条件 |
| --- | --- | --- | --- |
| 修改模块引用 | [全局依赖规则](../docs/architecture/dependency-rules.md) | 判断允许的直接依赖；不从示例推断 | 允许引用和版本归属明确 |
| 新增命名、注释或文本 | [开发约定](../docs/guides/conventions.md) | 核对语言、示例和占位处理 | 适用约定明确；不展开无关领域/部署文档 |
| 行为变化或准备验证 | [测试指南](../docs/guides/testing.md) | 选择有意义的最小检查范围 | 测试入口与集成限制明确 |
| 修改数据库或映射 | [持久化](../docs/infrastructure/persistence.md) | 查 DAO/PO、XML、扫描和映射条件 | 位置与检查明确，只沿相关连接/事务路由展开 |
| 修改 profiles 或启用服务 | [配置](../docs/infrastructure/configuration.md) | 核对本版依赖、Bean 和运行条件 | 所选服务条件明确，跳过其他能力 |
| 修改线程池或异步执行 | [执行](../docs/infrastructure/execution.md) | 查执行器、异常和生命周期 | 执行/失败/关闭要求明确 |
| 运行或部署应用 | [DevOps](../docs/dev-ops/README.md) | 选择实际 Compose 与脚本组合 | 只读使用的组合，不遍历所有服务 |

已加载且仍有效的入口无需重复全文读取；文档已修改、事实冲突或问题未解决时再重读。按当前任务条件选行；问题、边界和验证入口明确后停止展开，仅在影响范围扩大时跟进相关链接。链接是导航，不是必须全部读取的清单。

## P0实现与历史切片导航

当前完整后端已实现并通过G7综合及B18实际复现/恢复验证；[交付入口](../docs/project/delivery.md)拥有最新状态。以下B编号的计数/阶段边界是该切片当时事实，不代表当前能力缺失。

从[后端开发入口](../docs/project/development-entry.md)选择当前任务，放置与装配见[backend-design](../docs/architecture/backend-design.md)。当前已装配身份端口/服务/Case、V2 与 Mapper XML、显式教师 seed；模型见[domain](../docs/domain/README.md)，不得把候选设计当已实现能力。

B4的 [seed/activities.json](src/main/resources/seed/activities.json)及static/content包含3包13题52项真实素材；当前既随包提供，也由B5显式内容种子写入数据库；重种不覆盖不可变版本。ContentWebConfiguration使WAV返回audio/wav。ContentAssetsTest跨Java/Python摘要与完整WAV解码；ApiTest通过实际HTTP校验媒体类型。制作和复验见[内容](../docs/content/production/README.md)。

B5新增CurriculumConfiguration及显式ContentSeedConfiguration、V3和学生/安排/内容映射。local_backend辅助器已由B15补齐2教师/20合成学生/3内容包，显式开关/顺序/实际DB门禁见[受控种子](../docs/guides/backend-demo-seed.md)。StudentCurriculumHttpTest当前11项真实PG/HTTP测试，B5当时完整构建73项通过；B6当时构建92项通过，最新B7为122项；运行/seed开关见[指南](../docs/guides/backend-students-curriculum.md)。

B6新增LearningConfiguration、V4与LearningContextHttpTest；13项Context实际PG/HTTPS及6项纯模型测试通过，V4为11表补齐结构，尚无Attempt/Reward业务。 运行与恢复见[交接指南](../docs/guides/backend-learning-contexts.md)。

B7新增SelectEvidenceFixtureTest，借testResources加载原golden/invalid JSON并验证14个SELECT正反夹具；源字节一致且生产JAR不含测试夹具。Domain仍无JSON依赖。当前完整真实PG/HTTPS构建122项通过，B7模型上传接线留B8；见[证据重放指南](../docs/guides/backend-evidence-validation.md)。

B8由LearningConfiguration单点装配文档/验证器/Attempt服务/仓储/明细端口，新增attempt_mapper.xml、AttemptDocumentTest与10项真实AttemptHttpTest；当前134项全部通过。testResources另加载原replay-vectors，生产JAR无测试夹具；V1～V4不变。见[接收指南](../docs/guides/backend-attempt-ingestion.md)。

B10新增11项ProfileLifecycleHttpTest，实际PG/HTTPS/独立Session行锁、UPDATE回滚和真实PATCH交接协作。V1～V4/Bean/依赖/生产内容未改，见[生命周期](../docs/guides/backend-profile-lifecycle.md)。

B11新增10项ContextLifecycleHttpTest，实际PG/HTTPS下验证过期/注销/原ACTIVE恢复/历史与独立双设备及两种close-upload锁屏障；155项全量通过，实际无关唯一约束故障驱动修正。见[生命周期](../docs/guides/backend-context-lifecycle.md)。

B12 LearningConfiguration单点注册两个证据策略，新增4项固定ORDER oracle测试与6项真实PG/HTTPS；完整177项通过。原生产题包/资源/迁移未改，见[排序证据](../docs/guides/backend-order-evidence.md)。

B13新增10项AttemptReliabilityHttpTest，实际PG/HTTPS与独立锁屏障证明完整回滚/新xid、权限重读、主键竞争和真实commit后丢确认装饰器；当前全量187项/零跳过，见[幂等恢复](../docs/guides/backend-idempotency-recovery.md)。

B14 LearningConfiguration单点装配ProgressQueryPort/IProgressDao，V5覆盖索引、6纯规则和11真实ReportingHttpTest；204项全量通过/零跳过（108无DB/96实际PG/HTTPS）。 见[报表指南](../docs/guides/backend-reporting.md)。

B15受控学生种子新增纯DTO/独立Case和种子仓储端口、聚合同定义比较、同ID插入等待/锁后核对与显式App装配；普通所属HTTP路径不变。214项完整真实构建通过，具体放置、事务/环境限制及证明范围见[受控种子](../docs/guides/backend-demo-seed.md)。

当前B16综合验证已完成：225项真实PG/HTTPS全量零跳过、默认profile112通过/113条件跳过、四条真实迁移路径、52资源HTTPS、最终包Apifox92步348断言及1000执行/10会话38,259采样零失败（p95 20.42ms）。历史G6结果保留，最新证据见[G7](../docs/project/evidence/G7/README.md)；B17扩展、G7退出与B18复现交付仍待完成。

B17新增测试专用同型新包/第三精确版本策略，233项完整构建零跳过（117无DB/116实际PGHTTPS）、同包92步348断言与原生快照通过。生产两题型/payload1/三包52资源及全部生产文件未改；边界及实际证据见[扩展实验](../docs/guides/backend-extension-experiment.md)。

当前最终验证统一从[交付入口](../docs/project/delivery.md)读取：233项真实全量零跳过、117项默认通过/116条件跳过，21操作/11表/两验证器/三包52资源；新增内容实验不扩展生产题型，用户接受独立。
