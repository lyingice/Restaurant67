# Restaurant67 交接与进度总览（HANDOFF）

> 任何新会话/子智能体接续本项目前先读本文 + docs/EXPANSION.md（协作契约）。
> 本文汇总"讨论结论 + 已实现 + 环境/约定"，避免上下文丢失。
> 更新：2026-11-29。

## 0. 项目与构建
- 双版本：Forge 1.20.1（JDK17，ForgeGradle）+ NeoForge 1.21.1（JDK21，ModDevGradle）。业务逻辑两版必须一致。
- 结构：`common/`(纯Java,禁import MC/加载器) + `shared/resources`(共享资源) + `forge/` + `neoforge/`(各自加载器层+自包含模块子包)。
- 构建：`./gradlew :forge:build --offline`、`./gradlew :neoforge:build`（勿同时跑，Gradle缓存锁）。
- 环境注意：maven.neoforged.net 本机不可达；靠全局 init 脚本 `~/.gradle/init.d/r67-neoforge-local-repo.gradle` + 本地仓库 `_research/r67-neoforge-local-repo` 解析（仅对本工程生效）。网络恢复可删。
- 产物：`forge/build/libs/restaurant67-forge-1.20.1-1.0.0.jar`、`neoforge/build/libs/restaurant67-neoforge-1.21.1-1.0.0.jar`。

## 1. 梗来源（调研结论摘要；原始调研目录已清理，结论存此）
- 「67餐厅」出自 MJ宇宙 AI视频宇宙：胖小丑喊"领域展开·67餐厅"，必中拉入，规则"必须吃完这些东西，不然汪警卫会配你"。
- 机制内核：放弃必杀换绝对必中(束缚)；吃完才能走；最后一口不吃=无限滞留；只有领域能对抗领域；克制链 贵宾犬→67小丑→MJ(巧克力)；宿傩两张嘴吃×2；灭霸红肠+牛奶PTSD。
- 「横行霸道」参考 MJ宇宙蚁人梗"蚁人去哪了?"=缩小钻入宿主体内(肠道)。
- 合规红线：汪警卫/讲解石剥离历史人物谐音；"配"和谐为喜剧debuff；MJ用原创形象；不引用真实悲剧。

## 2. 已实现机制清单
核心(MVP1/2)：67营业执照右键展开封闭域(半径16)/蹲下开放域(×2无壳)；结界壳渐建40t→保持→最后5s急崩；封闭=不可挖/炸/传送(SealedRegions+DomainProtectionEvents)；捕获生物坐67餐桌(体型缩放/人形骑乘弯腿/坐姿识别学习SitLearning)；mobs每5s进食判定+进石升级+失败概率2.5%×(level+1)+失败停食+15s强秒杀(wang_pei bypass,死亡消息"被汪警卫给配了")；玩家/老板也坐椅可下椅、右键餐桌进食3次存活、15s不吃被杀；每玩家1域+溃散后冷却(持久化)；血量维持(每100t,中跌-200t,残血≤0.2立即崩)；泰坦Neo兼容(不清目标+非空兜底)。
反制批次：必中中和钩子SureHitNeutralizer；简易领域符(白圈,跟随使用者实时位置,完整度缩圈,敌域内快降)；落花之情符(自身效果自动中和)；可破坏结界(创造默认可破,配置barrierBreakableCreative,BarrierBreakEvent)。
合并结界(#23)：重叠封闭域→合并大壳(中心平均/半径覆盖),个别溃败不拆/全溃才清,优势者(血量最高)必中充斥,持久化。
模块结界壳：SealedRegions带ticks+snapshot；ModuleBarrierShells自动为tyrancy/sorcery/station/toilet封闭球建壳+急崩+清壳。
内部覆层渲染：主+模块内部暴露面渲染黑结界立方体；**Sodium兼容=相机自建视图矩阵(偏航/俯仰+平移)+世界坐标顶点,不读事件矩阵**。
其他agent模块(见docs/EXPANSION.md+各module.md)：intestine肠道维度(enterBody/exitBody/forceExpel,1格=4格)、station饥饿站台、toilet扎啤石螺母、sorcery奇异法术(加速消化/传送门GUI)、tyranny横行霸道(已接蚁人化:选宿主+enterBody+enterIntestine;1.21.1 SCALE=0.25,1.20.1肠道相对缩小)。

## 3. 协作契约（务必遵守,详见EXPANSION.md§0）
- 新领域/子系统=自包含模块子包,自带注册/网络/lang片段(docs/lang/<module>.json)/资源/文档;不改共享文件。
- lead独占共享:R67Items/Effects/EntityTypes/Blocks/Sounds/Tabs/Config/Network/Restaurant67Mod/DomainManager/DomainProtectionEvents/SimpleDomainManager/SureHitNeutralizer/shared lang/gradle。
- common纯Java;双版本镜像;注释简体中文;门禁两版build SUCCESSFUL。
- 工作流:executor实现/reviewer审查/Lang文案;主代理架构+集成+验证。

## 4. 已知限制
- 读档恢复的领域不续播渐建(壳按存档保留)。
- 非人形生物无真坐姿(仅人形骑乘弯腿)。
- 1.20.1无SCALE属性,横行霸道用肠道4x相对缩小(不render缩放)。
- 简易领域快降用"在他人域内"作代理。
- 玩家吃完=固定3次成功(常量)。
- Sodium下内部覆层已改相机自建矩阵;若仍异常优先查该4个OverlayRenderer。

## 5. 文档索引
- 本文 HANDOFF.md（总览/契约/限制）。
- EXPANSION.md（其他agent大扩展规格+协作契约）。
- SPEC.md(MVP1)/FIXES.md(审查修复)/MVP2.md(餐桌进食等)/D.md(封闭方案D)/SIT.md(坐姿识别)/BATCH.md(反制+玩家+血量+可破坏+合并)/MODULE_BARRIER.md(模块壳)/OPT2.md(跟随+内部渲染+蚁人化)。
- 模块文档:intestine.md/station.md/toilet.md/sorcery.md/tyranny.md + docs/lang/。
- README.md（用法/配置/构建）。
