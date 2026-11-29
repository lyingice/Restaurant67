# sorcery 模块（奇异法术，EXPANSION §E）

双版本镜像：`com.restaurant67.forge.sorcery` / `com.restaurant67.neoforge.sorcery`（各 18 个 Java 文件，客户端 GUI 在各自 client 子包）。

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
  粒子视觉 PORTAL+END_ROD，空渲染器）；冷却 1200tick=60s 存 SorceryPlayerData（overworld SavedData，退出重连有效）。
- 坐标备选：命名保存/点击回填/×删除，每玩家上限 6 条，SavedData 持久化，GUI 展示前 3 条。
- 普通非规则领域：SorceryDomainManager（按维度 SavedData），封闭半径 16/开放 32，持续 60s，
  封闭式注册 SealedRegions(type="sorcery")；必中仅加速消化（展开瞬间 II 级 10s + 每 5s 脉冲 I 级 6s），
  每次施加前查 SureHitNeutralizer；持有者离线/死亡/换维度即溃散；封闭脚底 END_ROD 粒子环。
- 站台专属选项条件显示：isInStationContext 目前按 restaurant67:station 维度判定，
  GUI 仅在该情境显示「楼层输入+传送」「把上层食物传送过来」。
- 网络：自有 SorceryNetwork（Forge SimpleChannel "sorcery" / NeoForge registrar "1"），
  S2C SorceryContextPacket（打开/原地刷新 GUI）+ C2S SorceryActionPacket（8 种动作，服务端统一校验）。

## TODO（lead 接线占位，均不 import 未存在的类）
- SorceryCaster.tryExpelIntruder：目标体内有横行霸道进入者时调用 IntestineManager.forceExpel 逼出（当前返回 false）。
- SorceryActionHandler.stationFloor / stationFood：调用 StationManager 楼层传送/上层取食（当前提示「尚未接线」）。
- SorceryActionHandler.isInStationContext：追加「站台领域内」判定（当前仅 station 维度）。
- SorceryPortalRenderer：美化传送门视觉（当前纯粒子）。

## 新增资源（只新增，未改既有文件）
- shared/resources/assets/restaurant67/models/item/sorcery_spell.json
- shared/resources/assets/restaurant67/textures/item/sorcery_spell.png（16×16 紫星金芯）
- 声音复用共享 domain_open/domain_close，未改 sounds.json。

## 编译
:forge:compileJava 与 :neoforge:compileJava（--offline）；多智能体并发时仅关注本模块子包错误。
