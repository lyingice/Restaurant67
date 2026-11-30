# sorcery 模块（奇异法术，EXPANSION §E）

双版本镜像：`com.restaurant67.forge.sorcery` / `com.restaurant67.neoforge.sorcery`（各 21 个 Java 文件，客户端 GUI 在各自 client 子包）。

## lead 集成接线（唯一需要做的）
- Forge：Restaurant67Mod 构造器调用 `SorceryMod.register(modBus)`。
- NeoForge：Restaurant67Mod 构造器调用 `SorceryMod.register(modEventBus)`。
- 其余全部自动：tick 驱动（SorceryEvents，GAME 总线）、创造页签追加（SorceryModEvents，MOD 总线）、
  传送门渲染器（client/SorceryClientEvents，MOD 总线 CLIENT 侧）均由 @EventBusSubscriber 自动注册。
- lang：把 docs/lang/sorcery.json 的 zh_cn/en_us 合并进 shared/lang（本模块未改共享 lang）。

## 已实现
- 物品 sorcery_spell（奇异法术，EPIC，附魔光效）：蹲下右键 → 服务端下发 SorceryContextPacket → 客户端打开 SorceryScreen；
  普通右键 → SorceryCaster.castDigest：射线取视野内目标（SorceryTargeting，方块遮挡裁剪）→
  R67Chat.sayAsPlayer 喊话「看我加速你的消化系统」→ 先查 SureHitNeutralizer.isNeutralized →
  nausea(CONFUSION)+hunger II 级 10 秒。
- 传送法术：GUI 三个 EditBox 输坐标 + 维度循环按钮（overworld/nether/end/intestine/station）→
  服务端校验后在玩家面前 2 格生成 SorceryPortalEntity（存在 100tick=5s，触碰即传送，每实体只传一次，
  视觉=圆形橙色传送门面，见下节）；冷却 1200tick=60s 存 SorceryPlayerData（overworld SavedData，退出重连有效）。
- 坐标备选：命名保存/点击回填/×删除，每玩家上限 6 条，SavedData 持久化，GUI 展示前 3 条。
- 普通非规则领域：SorceryDomainManager（按维度 SavedData），封闭半径 16/开放 32，持续 60s，
  封闭式注册 SealedRegions(type="sorcery")；必中仅加速消化（展开瞬间 II 级 10s + 每 5s 脉冲 I 级 6s），
  每次施加前查 SureHitNeutralizer；持有者离线/死亡/换维度即溃散；封闭脚底 END_ROD 粒子环。
- 站台专属选项条件显示：isInStationContext 目前按 restaurant67:station 维度判定，
  GUI 仅在该情境显示「楼层输入+传送」「把上层食物传送过来」。
- 网络：自有 SorceryNetwork（Forge SimpleChannel "sorcery" / NeoForge registrar "1"），
  S2C SorceryContextPacket（打开/原地刷新 GUI）+ C2S SorceryActionPacket（8 种动作，服务端统一校验）。

### 加速消化加强（腹泻 / 空腹 / 领域内失 AI）
- **累计与腹泻**：`SorceryDigestData`（按维度 SavedData，key = 实体 UUID）记录每个目标的累计次数。
  同一目标在 200t(10s) 窗口内被「加速消化」达到 **3 次** → 触发**腹泻**：
  按最大生命 15% 扣血（下限 2、上限 20，且**至少给对方留 1 点血**，不成为处决手段），
  播放 `PLAYER_BURP` + `CLOUD` 粒子，并给双方提示（施法者看「被加速消化到腹泻」，受害者看「肚子翻江倒海」）。
- **空腹**：腹泻后目标获得 `sorcery_fasting` 效果（自带 DeferredRegister `SorceryEffects`，HUD 倒计时）
  与同名 SavedData 窗口 400t(20s)。窗口内再次被加速消化**不累积也不造成伤害**（nausea/hunger 照给），
  施法者会收到「目标正在空腹，本次加速消化没造成伤害」；窗口结束给受害者「空腹感消退了」提示。
- **领域内失 AI**：如果腹泻发生时目标（生物）正处在**任一奇异法术领域球内**
  （`SorceryDomainManager.isInsideDomain`），则 `Mob.setNoAi(true)` + 清 target + 停寻路，
  空腹期间每 tick 保持失 AI；空腹结束按记录的原始状态恢复 AI（原本就已 noAi 的目标不接管归属，避免与其它领域抢控制权）。
- 领域必中脉冲同样计入累计，并把领域持有者作为「施法者」传入，因此领域内 3 次脉冲（≈15s）就会腹泻一次，
  之后在空腹/失 AI 之间循环（20s 空腹 ≈ 4 次脉冲的免疫期）。
- 状态全部持久化：重登/重启后空腹窗口与"待恢复 AI"记录仍在（实体不在加载范围时最多保留 10 分钟）。
- 新资源：`shared/resources/assets/restaurant67/textures/mob_effect/sorcery_fasting.png`（18×18 胃袋图标，新增未改既有文件）。

## TODO（lead 接线占位，均不 import 未存在的类）
- ~~SorceryCaster.tryExpelIntruder~~ 已接实：调用 `IntestineManager.expelIntrudersOf(host)` 逼出体内进入者（intestine 模块）。
- SorceryActionHandler.stationFloor / stationFood：调用 StationManager 楼层传送/上层取食（当前提示「尚未接线」）。
- SorceryActionHandler.isInStationContext：追加「站台领域内」判定（当前仅 station 维度）。
- ~~SorceryPortalRenderer：美化传送门视觉~~ 已实：圆形橙色传送门面（见上节），剩余可选打磨：门框做成独立模型/加音效。

### 圆形橙色传送门（视觉）
- **形态**：一面**临空立起的圆形橙色传送门**（直径 1.9 格，圆心在实体脚底 +1.0），
  用公告板（billboard）四边形实现——四边形始终正对相机，从任何角度都是「立着的一面圆门」。
- **贴图**：`textures/entity/sorcery_portal.png`（128×128 RGBA，四角透明）：
  内盘是橙色旋涡（中心亮白→橙→暗红，三条螺旋转臂 + 高热核心），外圈是一圈深棕金属门框
  （一侧高光 + 内侧橙色热光唇 + 外沿压暗），因此「圆形」和「门框」都由贴图本身给出。
- **三层动效**（`SorceryPortalRenderer`，双版本同逻辑）：
  1. 外圈能量光晕（半径 ×1.10，alpha 0.30，反向慢转）；
  2. 门面本体（alpha 0.94，顺时针 2.6°/tick）——旋涡在流动；
  3. 中心高亮核（只取贴图中心 40%，alpha 0.55，逆时针 5.4°/tick）——中心翻涌感。
  另有半径呼吸（±3.5%）、开场 6tick 淡入、最后 14tick 淡出（贴合 100tick 生命周期）。
- **光照**：全部顶点 `LightTexture.FULL_BRIGHT`，夜里/洞穴里也是亮的橙色；`shadowRadius = 0` 不投影。
- **服务端粒子**：沿用原有发粒子节奏，粒子类型从紫色 PORTAL 换成橙色 FLAME（+ END_ROD），
  只改观感，不参与任何判定。
- **生成脚本**：`tools/gen_sorcery_portal.py`（Pillow，幂等重跑即可改配色/旋臂数）。

## 新增资源（只新增，未改既有文件）
- shared/resources/assets/restaurant67/models/item/sorcery_spell.json
- shared/resources/assets/restaurant67/textures/item/sorcery_spell.png（16×16 紫星金芯）
- shared/resources/assets/restaurant67/textures/entity/sorcery_portal.png（128×128 圆形橙色传送门，tools/gen_sorcery_portal.py 生成）
- 声音复用共享 domain_open/domain_close，未改 sounds.json。

## 编译
:forge:compileJava 与 :neoforge:compileJava（--offline）；多智能体并发时仅关注本模块子包错误。
