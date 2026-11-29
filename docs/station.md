# station 模块（饥饿站台，EXPANSION §D）

## 方案
独立站台 pocket 维度 `restaurant67:station`（void 超平坦虚空），deploy 时程序化生成垂直圆柱塔楼。
主世界展开处生成可见圆柱标记结界（复用 `domain_barrier_67` 方块），并注册 `SealedRegions.addSphere(type="station")`。

## 子包
- `com.restaurant67.forge.station.*` / `com.restaurant67.neoforge.station.*`（双版本镜像，仅 API 适配）。

## 文件清单（每版本 13 个）
- StationRegistries：自带 DeferredRegister（物品 station_talisman / 实体 food_platform），暴露 register(IEventBus)（Forge）/ register(IEventBus)（NeoForge）。
- StationManager：SavedData（owner-keyed，统一存主世界），deploy/collapse/tick/takeFood/teleportToFloor/stealFoodFromAbove/handleLogin。
- StationTower：塔楼与标记结界程序化几何（生成/清理同循环）。
- StationTalismanItem：展开道具 use()。
- FoodPlatformEntity：食物平台实体（noSave，随站台重建）。
- StationNetwork / StationSyncPacket：自带网络通道与 S2C 状态包。
- StationEvents：GAME 总线 tick 驱动 + 登录补传送。
- StationCommands：DEV 指令 /r67station deploy|collapse|floor <n>|steal|info（权限 2）。
- client/ClientStationCache、client/FoodPlatformModel、client/FoodPlatformRenderer、client/StationClientEvents。

## 关键参数
- 楼层 N=12，层高 5，外半径 7，竖井孔半径 3，塔底 Y=64，区域 X 间距 64。
- 捕获半径 16；持续 2400t(120s)；冷却 1200t(60s)；平台每 200t(10s) 下降一层，到底重置补充（满载 24 份）。
- 标记结界半径 16、高 8。

## 暴露 API（供 sorcery 联动）
- `StationManager.get(ServerLevel|MinecraftServer)`
- `boolean teleportToFloor(ServerPlayer player, int floor)`：floor ∈ [0,11]，0 为底层。
- `int stealFoodFromAbove(ServerPlayer player)`：平台楼层高于玩家楼层时搬运最多 3 份，返回份数。
- `boolean takeFood(ServerPlayer, UUID stationOwner)`：右键平台取食。
- `boolean deploy(ServerPlayer)` / `boolean collapseOwner(MinecraftServer, UUID)`。
- 客户端 `ClientStationCache.isInStation()/getFloor()/getPlatformFloor()/getFoodCount()` 供 GUI 条件显示。

## 必中反制
捕获每个实体前调用 `SureHitNeutralizer.isNeutralized(originLevel, entity)`，返回 true 则跳过该次捕获。

## 集成（lead）
- Forge：`StationRegistries.register(modBus); StationNetwork.register();`（事件/命令/客户端经 @EventBusSubscriber 自动注册）。
- NeoForge：`StationRegistries.register(modEventBus); modEventBus.addListener(StationNetwork::register);`。
- lang：合并 docs/lang/station.json（zh_cn/en_us 两段）进 shared/lang。
- 创造物品栏未加 Tab（避免改 R67Tabs）；测试用 `/give @s restaurant67:station_talisman`。

## 已实现 / TODO
- 已实现：塔楼生成/清理、楼层随机分配与传送、平台逐层下降与到底补充、右键取食、上层先吃、溃散还原（含离线玩家登录补传送）、SealedRegions 注册/移除、必中反制、teleportToFloor/stealFoodFromAbove、双版本网络与渲染。
- TODO（联动占位）：sorcery GUI 的站台专属选项由 sorcery 模块调用上述 API 实现；本模块不 import 其它模块类。
- 说明：塔楼用原版方块（磨制安山岩楼板/石砖墙/海晶灯），标记结界复用既有 67 结界方块，均无需新增方块资源。

## 验收对照
塔楼生成✓ 楼层分配✓ 平台逐层下降✓ 取食✓ 溃散还原✓ SealedRegions✓ API 暴露✓ 双版本编译（见汇报）。
