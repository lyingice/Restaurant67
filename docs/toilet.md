# toilet 模块（扎啤石螺母，EXPANSION §F）

自包含模块，子包 `com.restaurant67.{forge|neoforge}.toilet`，双版本同名同逻辑。
不修改任何共享文件（R67Items/R67EntityTypes/R67Network/R67Sounds/shared lang 等）。

## lead 集成步骤
1. 在两个 Restaurant67Mod 构造器中调用 `ToiletModule.register(modBus)`（Forge/NeoForge 各自入口）。
   该调用接线：物品/实体 DeferredRegister、实体属性事件、创造栏注入（战斗栏）、网络通道/负载、客户端渲染器。
2. 服务端 tick 由 `ToiletEvents` 注解自动订阅（Forge @Mod.EventBusSubscriber / NeoForge @EventBusSubscriber），
   **不要**再手动 register，避免重复驱动。
3. 合并 `docs/lang/toilet.json`（结构 {zh_cn:{...}, en_us:{...}}）进 shared lang。
4. 封闭式结界已注册 SealedRegions（type="toilet"），DomainProtectionEvents 自动保护，无需额外接线。
5. 必中反制：施加前已调用 SureHitNeutralizer.isNeutralized，无需额外接线。

## 暴露 API
- `ToiletModule.register(IEventBus)`：模块总入口。
- `ToiletDomainManager.get(ServerLevel)` / `hasActiveGlobal(MinecraftServer, UUID)` / `tickAll(MinecraftServer)`。
- `ToiletDomainManager.ToiletDomainState`：owner/圆心/半径/开闭/victim/围观计数等只读快照。
- `ToiletItems.DRAFT_STONE_NUT`、`ToiletEntityTypes.PUBLIC_TOILET / GOLDEN_PYTHON / SPECTATOR_MOB`。
- `ToiletNetwork.syncDimension(ServerLevel)`：快照广播（模块内部已自动调用）。

## 已实现
- 物品「扎啤石螺母领域展开道具」：右键封闭 / 蹲下开放（半径×2），60s 冷却，全局唯一。
- 必中术式：视野射线优先、否则领域内最近生物；先查 SureHitNeutralizer，被反制则跳过。
  生成公厕实体 public_toilet，被命中者强制骑乘 + 每 tick 续骑/清零速度；Mob 冻结 NoAi（溃散还原），玩家补缓慢。
- 黄金巨蟒 golden_python（大便占位造型，无攻击、无 AI）。
- 围观实体 spectator_mob 每 3s 刷新一个（被击杀会补员，总生成上限 12），始终注视被命中者。
- 存活围观达到 5 → 羞愧三分支（只触发一次）：
  (1) hasPermissions(2) → 以本人命令源 performPrefixedCommand("kill")，并先以本人名义喊 "/kill"；
  (2) server.isPublished() 且 !isSingleplayerOwner → disconnect；
  (3) 兜底 forceKill（复用 wang_pei 伤害类型 + kill() 兜底）。非玩家生物直接 forceKill。
- 溃散（到期/使用者消失/被命中者消失）：removeSphere、discard 全部实体、释放硬控、广播同步。
- SavedData 持久化（owner-keyed）；三种实体 noSave，读档后按围观计数重建。
- 自有网络：Forge SimpleChannel / NeoForge CustomPacketPayload+StreamCodec，快照含围观计数。
- 占位模型/贴图（白色马桶/金棕盘绕大便/灰蓝人形）+ 物品图标，渲染器双版本注册。

## TODO（后续美化/联动，不影响编译与核心逻辑）
- 实体造型美化（Blockbench 精修马桶/巨蟒/围观模型与贴图）。
- 客户端结界覆层与围观计数 HUD（ClientToiletCache 已缓存快照，渲染未实现）。
- 与 intestine/sorcery 的联动钩子：暂无需求；如后续需要「被硬控者肠道联动」，
  在 enforceControl 处留 TODO 接入，不 import 其他模块尚未存在的类。
