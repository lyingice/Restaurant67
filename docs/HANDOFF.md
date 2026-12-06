# Restaurant67 交接与进度总览（HANDOFF）

> 任何新会话/子智能体接续本项目前先读本文 + docs/EXPANSION.md（协作契约）。
> 本文汇总"讨论结论 + 已实现 + 环境/约定"，避免上下文丢失。
> 更新：2026-12-06。

## 0. 项目与构建
- 双版本：Forge 1.20.1（JDK17，ForgeGradle）+ NeoForge 1.21.1（JDK21，ModDevGradle）。业务逻辑两版必须一致。
- 结构：`common/`(纯Java,禁import MC/加载器) + `shared/resources`(共享资源) + `forge/` + `neoforge/`(各自加载器层+自包含模块子包)。
- 构建：`./gradlew :forge:build --offline`、`./gradlew :neoforge:build`（勿同时跑，Gradle缓存锁）。
- 环境注意：maven.neoforged.net 本机不可达；靠全局 init 脚本 `~/.gradle/init.d/r67-neoforge-local-repo.gradle` + 本地仓库 `_research/r67-neoforge-local-repo` 解析（仅对本工程生效）。网络恢复可删。
- 本轮修复产物：`forge/build/libs/restaurant67-forge-1.20.1-1.2.5.jar`、`neoforge/build/libs/restaurant67-neoforge-1.21.1-1.2.5.jar`。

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
内部覆层渲染：主领域和模块的内部暴露面显示为黑色结界，原方块状态不变。双版本在 `AFTER_ENTITIES` 用独立缓冲立即提交；顶点先减相机位置，Forge 用事件的 `PoseStack` 旋转，NeoForge 由当前全局视图矩阵旋转。详见下方「光影兼容」。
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
- 内部覆层沿用实心方块且至少一面邻接空气的筛选规则；它是客户端遮盖，不会替换水、植被等原世界方块。

## 6. 变更记录（2026-11-29 晚，本轮）

### 已修复
- **创造页签漏物品**：`R67Tabs` 改为集中列出全部 8 个物品（营业执照/简易领域/落花之情/饥饿站台/扎啤石螺母/奇异法术/横行霸道/肠道方块），作为创造栏单一真源；删除各模块重复注入类（SorceryModEvents/TyrannyModEvents）。
  - 原 bug：Forge 侧注入比较写成 `event.getTabKey().location().equals(R67Tabs.RESTAURANT67.getKey())`，左边 ResourceLocation、右边 ResourceKey，**类型不同恒为 false**，导致奇异法术/横行霸道从未出现在页签；饥饿站台/肠道方块则完全没写注入。
- **老板自己被送上餐桌**：`R67Config.ownerImmune` 默认从 false 改回 **true**。`affectPlayers` 仍为 true，其他玩家照常被捕获。
- **横行霸道视角包 NPE**：`TyrannyNetwork.sendView` 对无网络连接的玩家发包会抛 `Connection.channel() is null`，已加跳过判断（真实玩家不受影响）。
- **物品模型指向错误**：简易领域/落花之情的模型 `layer0` 曾误指 `business_license_67`，已改为各自纹理。

### 视觉
- 简易领域粒子环复刻 purgatory-domain：28 点彩色尘埃环、颜色按完整度白→金→红→黑分段、半径收缩、转速随完整度下降加快（`SimpleDomainParticleRenderer` 双版本）。
- 纹理替换为用户提供的 clastar 素材：简易领域/落花之情/肠道方块。

### 新增工具
- `DevSelfTest`（双版本）：运行目录存在 `do-selftest.flag` 时，服务端启动后跑一次多人领域自检（FakePlayer 模拟 2 玩家），输出 `[SELFTEST] PASS/FAIL`，跑完删 flag。**14 项双版本全 PASS**。
  - 覆盖：领域展开/重复拒绝/多人并存/实体冻结/老板免疫/简易领域中和/四模块展开/SealedRegions 登记/溃散还原/横行霸道展开。

### 明确决策（勿当 bug 处理）
- **横行霸道蚁人化缩放保持双版本不一致**：NeoForge 用 `Attributes.SCALE=0.25` 真缩小；Forge 1.20.1 无该属性，仅用肠道「1 格 = 4 格」相对缩小表现。用户 2026-11-29 明确选择「保持现状」，**不引入 Pehkui/Mixin**。

### 未覆盖（需真人客户端验证）
- 粒子/结界壳/覆层观感、奇异法术 GUI 交互、相机附身（第一/三人称、跨维度首包延迟）、实体造型（公厕/黄金巨蟒/围观群众/食物平台仍为程序化占位）。

## 7. 变更记录（2026-11-29 深夜，第二轮需求）

### 67餐厅 · 玩家效果改造
- **取消**「吃够 3 次即免疫领域」：`isReleasedFor` 恒 false，旧存档存活名单一并失效。
- 玩家改为**持续进食**：15 秒不吃即被汪警卫配（死期判定对所有被捕获实体生效）。
- 玩家失败率 **0.12 × (已吃口数+1)**（生物 0.025），失败可续吃但概率累积；玩家**不参与** 5 秒自动进食轮询，只认主动右键。

### 改名（仅物品显示名，领域提示保留）
- 饥饿站台领域展开道具 → **饥饿站台门票**；横行霸道领域展开道具 → **横行「霸」道**；扎啤石螺母领域展开道具 → **公厕**。

### 奇异法术 · 加速消化加强
- 10 秒窗口内累积 3 次 → 腹泻：伤害 = 最大生命 15%（下限 2 / 上限 20），**留 1 点血不致死**。
- 腹泻后**空腹 20 秒**：期间不累积不伤害，`sorcery_fasting` 效果显示倒计时。
- 领域内腹泻会**暂时剥夺 AI**，空腹结束恢复；**不接管**本已 NoAi 的目标（避免与 DomainManager 抢控制）。
- 状态存 `restaurant67_sorcery_digest`（SavedData），常量在 `SorceryDigestData` 顶部可调。

### 饥饿站台 · 大规模改造
- **3×3 食物格**（`StationFoodGrid`）：食物被取走 → **空木碗**；全部只剩木碗 → 每格变成**黄金巨蟒**。
- 黄金巨蟒可吃，吃掉获得重 debuff（反胃/中毒/虚弱/缓慢 III、饥饿 IV、失明、挖掘疲劳 II）；吃完变 EMPTY，什么都不剩。
- 普通实体在平台到层时**自动取一份**并回血；玩家必须右键平台手动取。
- **楼层禁建禁拆**：站台塔楼内非本层操作被取消（老板与权限 2 放行，`enforceFloorProtection` 可关）。
- **升降板可站立**：`FoodPlatformEntity` 实体尺寸 6×0.25、可碰撞，顶面与楼面齐平。
- **换层回退**：每 5t 校正楼层，越层即传回本层走道；例外走 `StationFloorPass.setProvider`。
- **饥饿机制杀**：超 `starveTimeoutTicks`（默认 3000t）半程警告 → wang_pei 真伤害 + kill 兜底，施加前查必中中和。
- **时长 ×3**（默认 7200t）+ 全部参数走 `StationConfig`（`config/restaurant67-server.toml`）。

### 集成
- `Restaurant67Mod` 接线 `StationFloorPass.setProvider`：**奇异法术领域拥有者可在站台自由换层**。
- lang 合并至 149 键（zh/en 对齐）。

### 验证
- 双版本 `:build` SUCCESSFUL。
- `DevSelfTest` 双版本各 **14/14 PASS**（站台大改后重跑，deploy/溃散链路未回归）。

### 待人工验证
- 平台站立手感、3×3 格与巨蟒观感、饥饿处决节奏、`config/restaurant67-server.toml` 是否正常生成。

## 8. 光影兼容（2026-12-06）

- 修复封闭式 67 餐厅在 Iris 光影下地面仍为草地的问题。旧覆层漏减相机坐标，NeoForge 还会重复应用相机旋转；Iris/Oculus 接管共享实体缓冲后，按类型调用 `endBatch` 不会立即绘制。
- 两版的主领域与模块覆层统一在 `AFTER_ENTITIES`（半透明地形和光影深度快照前），用独立 `MultiBufferSource` 提交相机相对坐标。NeoForge 已移除旧 Iris Mixin 与编译依赖。覆层纯客户端绘制，不换地面方块，溃散后显示原地形。
- 双版本离线构建通过。NeoForge 21.1.250 实测 Iris 1.8.14-beta.1 + Sodium 0.8.13 + Complementary Reimagined r5.8.1，也用 Iris 1.8.12 开发版 + Sodium 0.6.13 + Complementary r5.10.1 回归：展开后覆盖为黑色，转动视角未偏移，溃散后恢复草地，服务端草方块未变。
- Forge 47.4.21 使用最终构建包，实测 Oculus 1.8.0 + Embeddium 0.3.31 + Complementary Reimagined r5.9.3：封闭式 67 餐厅展开后地面呈黑色，溃散后恢复为原草地。

## 5. 文档索引
- 本文 HANDOFF.md（总览/契约/限制）。
- EXPANSION.md（其他agent大扩展规格+协作契约）。
- SPEC.md(MVP1)/FIXES.md(审查修复)/MVP2.md(餐桌进食等)/D.md(封闭方案D)/SIT.md(坐姿识别)/BATCH.md(反制+玩家+血量+可破坏+合并)/MODULE_BARRIER.md(模块壳)/OPT2.md(跟随+内部渲染+蚁人化)。
- 模块文档:intestine.md/station.md/toilet.md/sorcery.md/tyranny.md + docs/lang/。
- README.md（用法/配置/构建）。