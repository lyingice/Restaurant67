# Restaurant67 领域展开大扩展规格（EXPANSION）

> 基线：commit e7e36a4（机制补全批次已编译通过）。本规格在其上叠加 6 组新内容。
> 双版本：Forge 1.20.1（JDK17）+ NeoForge 1.21.1（JDK21），业务逻辑必须一致。
> 共享纯 Java 逻辑放 common/（禁 import net.minecraft/加载器类）；共享资源放 shared/resources。
> 注释简体中文。门禁：:forge:build 与 :neoforge:build 均 SUCCESSFUL。

## 0. 总体架构与协作契约

### 0.1 模块化（避免共享文件冲突）
每个新领域/子系统是一个**自包含模块**，放在独立子包，互不覆盖：
- com.restaurant67.{forge|neoforge}.intestine.*   肠道维度
- com.restaurant67.{forge|neoforge}.station.*     饥饿站台
- com.restaurant67.{forge|neoforge}.toilet.*      扎啤石螺母
- com.restaurant67.{forge|neoforge}.sorcery.*     奇异法术
- com.restaurant67.{forge|neoforge}.tyranny.*     横行霸道（lead 负责，依赖缩放决策）

每个模块自带：
- 自己的 DeferredRegister（物品/效果/实体/方块/声音），暴露 `register(IEventBus modBus)`（Forge）/
  对应 NeoForge 注册入口；**不要**改 R67Items/R67Effects/R67EntityTypes/R67Blocks/R67Sounds/R67Tabs。
- 自己的网络包类 + 自己的 `XxxNetwork` 注册助手（暴露 register 方法），**不要**改 R67Network。
- 自己的 lang 片段写到 docs/lang/<module>.json（lead 合并进 shared/lang），**不要**改 shared/lang。
- 自己的新资源文件（模型/贴图/方块状态/dimension JSON）只**新增**，不改既有文件。
- 自己的模块文档 docs/<module>.md。

**lead 独占的共享文件**（子智能体禁止编辑）：
R67Items/R67Effects/R67EntityTypes/R67Blocks/R67Sounds/R67Tabs/R67Config/R67Network/
Restaurant67Mod/DomainManager/DomainProtectionEvents/SimpleDomainManager/SureHitNeutralizer/
shared/resources/assets/restaurant67/lang/*.json、build.gradle、settings.gradle、gradle.properties。
lead 在集成阶段把各模块 register 接进 Restaurant67Mod、合并 lang、接线网络与保护事件。

### 0.2 共享基础设施（lead 已提供，子智能体直接调用）
- `R67Chat.sayAsPlayer(ServerLevel level, ServerPlayer speaker, String text)`：
  以「<玩家名> 文本」样式向该维度所有玩家广播，读起来像使用者本人发言（跨版本稳健，非签名聊天）。
- `SealedRegions`（按 ServerLevel 聚合各领域的封闭球）：
  `addSphere(ServerLevel, UUID owner, String type, double cx,cy,cz, double r)`、
  `removeSphere(ServerLevel, UUID owner, String type)`、
  `isSealed(ServerLevel, BlockPos)`、`contains(ServerLevel, double x,y,z)`。
  新领域封闭式结界把球注册进来即可被 DomainProtectionEvents 保护（lead 已接线）。
- `SureHitNeutralizer.isNeutralized(ServerLevel, LivingEntity)`（已存在）：
  **所有新领域的必中效果在施加前必须先检查它**；返回 true 则跳过该次必中（简易领域/落花之情可反制）。

### 0.3 双版本镜像规则
- forge 与 neoforge 同名同逻辑，仅 API 适配差异。
- 网络：Forge 用 SimpleChannel（R67Network 现有模式）；NeoForge 用 CustomPacketPayload +
  StreamCodec + RegisterPayloadHandlersEvent（见 neoforge/network/R67Network.java 与 SimpleDomainSyncPacket）。
- 实体注册：Forge EntityType.Builder...build("id")；NeoForge 21.1 build(ResourceLocation) 或持 DeferredRegister。
  参考各自 R67EntityTypes。
- 维度/世界生成：Forge 与 NeoForge 的 ChunkGenerator codec 注册方式不同，分别适配（见 §2）。
- 配置：新模块如需配置，自带 ConfigSpec 并在 register 时注册，不改 R67Config。

### 0.4 验收
- 各模块：:forge:compileJava 与 :neoforge:compileJava 通过（模块文件被 srcDir 纳入编译）。
- 集成后：:forge:build / :neoforge:build SUCCESSFUL；lead 用 runClient/runServer 做关键路径手测。
- 必中反制：简易领域/落花之情能中和新领域必中（用 SureHitNeutralizer）。

---

## A. 67餐厅：使用者自动喊话（lead 已实现）
deploy 展开时，使用者自动向该维度广播：
「这里是67餐厅，你们必须吃完这些东西，不然汪警卫会配你们。」
用 R67Chat.sayAsPlayer。封闭式/开放式都喊。

## B. 横行霸道（tyranny，lead 负责，待缩放决策）
- 新物品「横行霸道领域展开道具」。右键展开领域（封闭/开放式，蹲下=开放）。
- 必中术式作用于**使用者自身**：移动速度提升。【用户决策 2026-11-29：**先跳过缩小体型**，其余照做；缩小后续再补】
  加速前先查 SureHitNeutralizer（自身可被反制则不加速）。缩小机制预留 TODO，不引入 Pehkui/Mixin。
- 领域存续期间，手持该道具右键**非当前被同术式缩小**的目标 → 进入其体内（传送到肠道维度，见 §C）。
  「同等术式者若领域溃败体型已恢复正常」仍可作为目标判定成功。
- 进入肠道后：
  - 肠道内破坏方块 → 对被进入者（宿主）造成伤害（§C 提供钩子）。
  - 手持道具右键 → 切换进入宿主的**第一/第三人称视角**（远程观战相机）。
  - 蹲下右键 → 退出肠道维度，回到宿主所在位置（主世界）。
- 视角实现（lead 设计）：VIEWING 态把使用者临时传送到宿主所在维度、设旁观/隐身、客户端相机绑定宿主实体；
  右键循环 第一人称→第三人称→回到肠道；蹲下右键彻底退出。跨维度相机用「临时转移+相机绑定」而非真跨维度渲染。
- 领域溃散/使用者死亡/退出 → 还原体型、清除缩小与加速、若在肠道则强制退出。

## C. 肠道维度（intestine 模块）
**比例**：主世界 1 格 = 肠道 4 格。进入时把宿主主世界坐标 ×4 映射到肠道坐标。
**世界**：全由肠道方块构成的实心肉质世界，用「雕刻器」式程序化 carving 挖出**规律盘绕的肠腔隧道**，
没有地面/海洋/天空（ enclosed 肉质）。肠道方块亮度 10。
- 新方块 `intestine_block`：肉质贴图、lightEmission=10、可被生存破坏（破坏触发宿主伤害）。
- 新维度 `restaurant67:intestine`：dimension_type 无 skylight（has_skylight=false）、有 ceiling（enclosed）、
  ambientLight 低；隧道靠肠道方块自身亮度 10 照明。
- 世界生成：自定义 ChunkGenerator，实心填充 intestine_block，再按**规律正弦/螺旋盘绕** carve 出主隧道+ periodic 膨大（结肠袋状），
  看起来像真实肠道。Forge/NeoForge 分别注册 codec。
**绑定**：一个共享肠道维度，按宿主分配独立区域（region），区域与宿主 UUID 绑定，SavedData 持久化。
  提供 API（供 tyranny/sorcery 调用）：
  - `IntestineManager.get(ServerLevel)`
  - `enterBody(ServerPlayer intruder, LivingEntity host)`：分配/复用宿主区域，把 intruder 传送到肠道对应坐标，记录绑定。
  - `exitBody(ServerPlayer intruder)`：把 intruder 传回宿主主世界位置，清绑定。
  - `isInIntestine(ServerPlayer)` / `getHost(ServerPlayer intruder)`
  - `forceExpel(ServerPlayer intruder)`：被「加速消化系统」逼出（sorcery 调用），等价 exitBody 但附带宿主反胃反馈。
  - `hostForBlock(ServerLevel intestineLevel, BlockPos)`：按区域反查宿主 UUID（破坏伤害用）。
**破坏伤害**：肠道内方块被破坏 → 找到宿主 → 对宿主造成一定伤害（lead 接线 BreakEvent，或模块自带事件监听）。
**验收**：能进入/退出、坐标 ×4、隧道规律盘绕、亮度 10、破坏伤宿主、区域绑定持久化。

## D. 饥饿站台（station 模块）
**结论（lead 决策，用户 2026-11-29 已认可）**：球形封闭结界无法表现「垂直监狱+ descending 食物平台」。采用**独立站台 pocket 维度**：
  void 世界 + 程序化生成的**垂直圆柱塔楼**（多层楼板、中央竖井），捕获者被拉入并分配到不同楼层；
  食物平台实体沿中央竖井**逐层下降**，玩家可在平台经过本层时取食；下层只能吃上层剩下的。
  主世界展开处生成可见的圆柱标记结界（注册 SealedRegions）。
  备选（未采用）：主世界内原地生成塔楼+备份恢复方块——风险高、易残留，故用 pocket 维度。
- 新维度 `restaurant67:station`（void/超平坦虚空），塔楼由代码在 deploy 时生成于分配坐标。
- 楼层数 N（如 12）、层高（如 5 格）、中央竖井孔径。捕获实体随机分配楼层。
- **食物平台实体** `food_platform`：承载食物物品，从顶层沿竖井每隔 T 秒下降一层；到底后重置/补充。
- 取食：玩家右键平台/平台上的食物 → 获得食物；平台食物有限，上层先吃。
- 领域溃散 → 所有捕获者传回主世界原位，塔楼清理。
- 与奇异法术联动（§E）：站台内 GUI 出现「选楼层传送」「把上层食物传送过来」专属选项。
**验收**：塔楼生成、楼层分配、平台逐层下降、取食、溃散还原、与 sorcery GUI 联动接口暴露。

## E. 奇异法术（sorcery 模块）
- 新物品「奇异法术」。
- **蹲下右键** → 打开 GUI（客户端 Screen），选择进阶功能；特殊情境显示专属选项。
- **普通右键**（默认）→ 加速消化系统：对视野内目标使用，喊话「看我加速你的消化系统」，
  给目标反胃(nausea)+饥饿(hunger)负面 buff。必中前查 SureHitNeutralizer。
  联动：若目标体内有横行霸道进入者（查 IntestineManager.getHost/绑定），把进入者**逼出**（forceExpel）。
- **传送法术**（基础，随时可用）：GUI 输入坐标+选维度 → 开启一个传送门（存在 5s，冷却 60s），进入即传送到目标。
  可保存坐标备选（持久化到玩家/物品 NBT 或 SavedData）。
- **站台专属选项**（仅在 station 维度/领域内显示）：
  - 选择要去的楼层传送；
  - 直接把上层的食物传送过来（若有）。
- **领域展开**：奇异法术无专属规则领域，只能展开普通非规则领域（封闭/开放），必中效果仅「加速消化系统」。
**GUI**：客户端 Screen + 按钮/输入框；服务端用网络包接收选择并执行。坐标输入用 EditBox，维度用循环按钮。
**验收**：GUI 打开/选择、加速消化+喊话+逼出联动、传送门 5s/冷却 60s/坐标保存、站台专属选项条件显示。

## F. 扎啤石螺母（toilet 模块）
- 新物品「扎啤石螺母领域展开道具」。右键展开领域（封闭/开放）。
- 必中术式：为被命中者生成**公厕实体** `public_toilet`，把被命中者**硬控在公厕上**（骑乘/定身，先查 SureHitNeutralizer）。
- 生成**黄金巨蟒**实体 `golden_python`（其实是大便，搞笑造型，无攻击）。
- 随时间流逝，周围随机刷新几个**无攻击能力的围观实体** `spectator_mob`。
- 当围观实体数量达到 **5** → 被命中者因羞愧执行：
  1. 若开启作弊（有权限）→ 自己输入 /kill 杀自己（动用指令，趣味性）；
  2. 否则若处于局域网且非房主 → 退出服务器（disconnect）；
  3. 以上都做不到 → 被秒杀的自杀（forceKill，与 1 的区别是 1 动用了指令）。
  对非玩家生物：达到 5 围观直接 forceKill。
- 权限/房主判定：Forge/NeoForge 用 player.hasPermissions(2) 判作弊；局域网房主判定用
  server.isSingleplayerOwner() / 集成服务器 owner 比对（非房主且 LAN → 可 disconnect）。
- 领域溃散 → 清理公厕/巨蟒/围观实体，释放被硬控者。
**验收**：公厕硬控、巨蟒生成、围观渐增到 5、三分支羞愧逻辑（作弊 kill / LAN 非房主退出 / 兜底秒杀）、溃散清理。

---

## 集成顺序（lead）
1. 共享 infra（R67Chat/SealedRegions）+ A 喊话。【已完成】
2. 并行子智能体：intestine / station / toilet / sorcery（各自模块，禁改共享文件）。
3. lead 集成：接 register、合并 lang、接网络/保护/中性化钩子、tyranny（待缩放决策）。
4. 双版本 build + runClient/runServer 关键路径手测 + 必中反制验证。
5. 提交（推送由用户决定）。
