# station 模块（饥饿站台，EXPANSION §D + 本轮大规模改造）

## 方案
独立站台 pocket 维度 `restaurant67:station`（void 超平坦虚空），deploy 时程序化生成垂直圆柱塔楼。
主世界展开处生成可见圆柱标记结界（复用 `domain_barrier_67` 方块），并注册 `SealedRegions.addSphere(type="station")`。

## 子包
- `com.restaurant67.forge.station.*` / `com.restaurant67.neoforge.station.*`（双版本镜像，仅 API 适配）。

## 本轮用户规格 → 实现对照

| # | 需求 | 实现位置 | 说明 |
|---|------|----------|------|
| 1 | 楼层权限：不同楼层不能放置/破坏方块 | `StationManager.mayModifyBlock` + `StationEvents.onBlockBreak/onBlockPlace` | 仅站台维度塔楼内生效；非本层、未分配楼层一律取消并提示；老板本人与权限 2 放行；`StationConfig.enforceFloorProtection` 可关 |
| 2 | 美食升降板可站立 | `FoodPlatformEntity`（`canBeCollidedWith()=true`、`noPhysics=false`、实体尺寸 6×0.25）+ 注册尺寸 | 平台顶面与该层楼面齐平，可直接踩上去；模型在渲染器放大 3 倍对齐 6×6 |
| 3 | 严格限制换层 + 回退 | `StationManager.enforceFloors`（每 5t 检查）+ `StationFloorPass` | 跑到别人楼层/掉进竖井的实体被传回自己楼层的走道；例外走可注册判定接口 `StationFloorPass.setProvider`（TODO：sorcery 集成时接入奇异法术拥有者） |
| 4 | 饥饿机制杀 | `StationManager.checkStarvation`（每 20t） | 超过 `starveTimeoutTicks`（默认 3000t=150s）→ 半程先警告 → 处决（wang_pei 真伤害 + kill 兜底 + 提示与广播）；施加前查 `SureHitNeutralizer`，被中和则重新计时 |
| 5 | 取食规则 | `onFloorArrive`（非玩家自动）/ `takeFood`（玩家右键） | 非玩家实体在平台到达本层时自动取走一份并回血；玩家必须右键平台手动取 |
| 6 | 3×3 食物格刷新 | `StationFoodGrid`（9 格）+ `refillGrid` | 平台承载九格；平台下降到底重置时九格全部刷新为可获取食物 |
| 7 | 空木碗 | `StationFoodGrid.takeFood` → `Kind.BOWL` | 取走后该格渲染为原版木碗 |
| 8 | 全部取完变黄金巨蟒 | `checkAllFoodGone` + `StationGoldenPythonEntity` | 九格再无 FOOD（只剩木碗）时全部木碗→蟒（每格一个实体，盘在格上） |
| 9 | 黄金巨蟒可吃（重 debuff） | `eatGoldenPython` / `eatGoldenPythonAt` | 右键蟒：反胃 III、中毒 III、虚弱 III、缓慢 III、饥饿 IV、失明、挖掘疲劳 II；施加前查 `SureHitNeutralizer` |
| 10 | 吃完即消失 | `grid.clearCell` + 实体 discard | 该格变 EMPTY（什么都不剩） |
| 11 | 持续时间 ×3 + 可配置 | `StationConfig`（自带 ConfigSpec，调用 `register()` 时注册） | 默认 7200t（原 2400t 的 3 倍），可调 20..72000；冷却/下降间隔/饥饿时限/各项开关均可配置 |
| 12 | 既有功能保留 | 塔楼生成、楼层分配、逐层下降、溃散还原、`SealedRegions`、`teleportToFloor`、`stealFoodFromAbove` | 全部保留；`teleportToFloor` 即「奇异法术拥有者自由换层」通道（会把记录楼层同步为目标层） |

## 文件清单（每版本）
- `StationRegistries`：物品 `station_talisman`、实体 `food_platform` / `station_golden_python`；并在 `register(IEventBus)` 里注册模块自带 SERVER 配置。
- `StationConfig`：模块自带 ConfigSpec（不改共享 R67Config），读取均有兜底。
- `StationFoodGrid`：3×3 九格状态机（FOOD/BOWL/PYTHON/EMPTY）+ NBT 持久化。
- `StationFloorPass`：换层例外判定扩展点（TODO：sorcery 接入）。
- `StationManager`：SavedData（owner-keyed，存主世界）；deploy/collapse/tick/takeFood/eatGoldenPython/teleportToFloor/stealFoodFromAbove/handleLogin/mayModifyBlock。
- `StationTower`：塔楼与标记结界几何 + 楼层/格位换算（`floorAt`/`platformY`/`cellOffsetX/Z`/`insideTower`）。
- `StationTalismanItem`：展开道具。
- `FoodPlatformEntity`：美食升降板（碰撞体 + 9 格同步显示）。
- `StationGoldenPythonEntity`：站台版黄金巨蟒（纯装饰 + 可吃；渲染沿用共享贴图 `textures/entity/golden_python.png`，代码独立实现在本子包）。
- `StationNetwork` / `StationSyncPacket`：自带网络通道与 S2C 状态包。
- `StationEvents`：GAME 总线 tick / 登录 / 换维度 / 方块放置与破坏拦截。
- `StationCommands`：`/r67station deploy|collapse|floor <n>|steal|info|cells|python|starve`（权限 2）。
- `client/`：`ClientStationCache`、`FoodPlatformModel/Renderer`、`StationGoldenPythonModel/Renderer`、`StationClientEvents`。

## 关键参数
- 楼层 N=12，层高 5，外半径 7，竖井孔半径 3（平台 6×6 正好填满），塔底 Y=64，区域 X 间距 64。
- 捕获半径 16；持续 7200t（360s，可在配置里改）；冷却 1200t；平台每 200t（10s）下降一层；饥饿处决 3000t。
- 标记结界半径 16、高 8。3×3 格间距 2 格。

## 暴露 API（供 sorcery 联动）
- `StationManager.get(ServerLevel|MinecraftServer)`
- `boolean teleportToFloor(ServerPlayer player, int floor)`：floor ∈ [0,11]，0 为底层（自由换层通道）。
- `int stealFoodFromAbove(ServerPlayer player)`：平台楼层高于玩家楼层时搬运最多 3 份，被搬走的格变空木碗。
- `boolean takeFood(ServerPlayer, UUID stationOwner)`：右键平台取食/吃蟒。
- `boolean eatGoldenPython(ServerPlayer, StationGoldenPythonEntity)`：右键蟒。
- `boolean deploy(ServerPlayer)` / `boolean collapseOwner(MinecraftServer, UUID)`。
- `static boolean mayModifyBlock(ServerLevel, Player, BlockPos)`：楼层权限判定（事件层调用）。
- `StationFloorPass.setProvider(entity -> ...)`：换层例外（TODO(sorcery)）。
- 客户端 `ClientStationCache.isInStation()/getFloor()/getPlatformFloor()/getFoodCount()` 供 GUI 条件显示。

## 必中反制
- 捕获实体前、饥饿处决前、黄金巨蟒 debuff 前都先调用 `SureHitNeutralizer.isNeutralized(level, entity)`；被中和则跳过并重新计时/保留蟒。

## 集成（lead）
- Forge：`StationRegistries.register(modBus); StationNetwork.register();`（事件/命令/客户端经 @EventBusSubscriber 自动注册）。
- NeoForge：`StationRegistries.register(modEventBus); modEventBus.addListener(StationNetwork::register);`。
- lang：合并 docs/lang/station.json（zh_cn/en_us 两段）进 shared/lang。
- 创造物品栏未加 Tab（避免改 R67Tabs）；测试用 `/give @s restaurant67:station_talisman`。

## 已实现 / TODO
- 已实现：上文 12 条需求全部落地；双版本 `:forge:compileJava`、`:neoforge:compileJava` 通过。
- TODO（联动占位）：sorcery 模块集成时调用 `StationFloorPass.setProvider(...)` 让奇异法术拥有者可自由换层；本模块不 import 其它模块类。
- 说明：塔楼用原版方块（磨制安山岩楼板/石砖墙/海晶灯），标记结界复用既有 67 结界方块，蟒复用共享贴图，均无需新增方块/贴图资源。
- 未验证（需真人客户端）：平台站立手感、3×3 格观感、蟒造型、饥饿处决提示节奏。
