# toilet 模块（无限手套，原「扎啤石螺母」，EXPANSION §F 改造版）

自包含模块，子包 `com.restaurant67.{forge|neoforge}.toilet`，双版本同名同逻辑。
**包名与类名沿用 toilet**（跨文件引用多，不改包路径）；显示名与玩法整体改为「无限手套」。
不修改任何共享文件（R67Items/R67EntityTypes/R67Network/R67Sounds/shared lang 等）。

## lead 集成步骤
1. 在两个 Restaurant67Mod 构造器中调用 `ToiletModule.register(modBus)`（Forge/NeoForge 各自入口）。
   该调用接线：物品 DeferredRegister、创造栏注入（战斗栏）、模块 SERVER 配置（ToiletConfig.SPEC）、网络通道/负载。
2. 服务端 tick 由 `ToiletEvents` 注解自动订阅（Forge @Mod.EventBusSubscriber / NeoForge @EventBusSubscriber），
   **不要**再手动 register，避免重复驱动。
3. 合并 `docs/lang/toilet.json`（结构 {zh_cn:{...}, en_us:{...}}）进 shared lang。
   **注意**：旧的公厕/巨蟒/围观 lang 键已删除，合并后 shared lang 里的同名旧键可以一并清掉。
4. 封闭式结界已注册 SealedRegions（type="toilet"，值不变，ModuleBarrierShells 无需改动），
   DomainProtectionEvents 自动保护，无需额外接线。
5. 必中反制：每次结算前已调用 SureHitNeutralizer.isNeutralized，无需额外接线。
6. 物品 id 仍是 `draft_stone_nut`（旧存档里的手套不会变成空气），只改了显示名与贴图。
   贴图为程序化生成的 16×16 像素画（`shared/resources/assets/restaurant67/textures/item/draft_stone_nut.png`，
   金色拳套 + 四指节/拇指/手背共六颗原石配色宝石）；生成脚本为本地临时脚本 `_research/gen_gauntlet.py`（不入库）。

## 暴露 API
- `ToiletModule.register(IEventBus)`：模块总入口。
- `ToiletDomainManager.get(ServerLevel)` / `hasActiveGlobal(MinecraftServer, UUID)` / `tickAll(MinecraftServer)`。
- `ToiletDomainManager#cast(ServerPlayer, ServerLevel, boolean open)` → `CastResult`：物品右键入口（含人脸识别）。
- `ToiletDomainManager#deploy(ServerPlayer, ServerLevel, boolean open)` → boolean：底层展开（**不做**人脸识别，
  返回值确定性，供 DevSelfTest 等集成自检直接调用）。
- `ToiletDomainManager.ToiletDomainState`：owner/圆心/半径/开闭/nextSnapTick/kills 只读快照。
- `ToiletItems.DRAFT_STONE_NUT`（物品 id `draft_stone_nut`）。
- `ToiletConfig`：模块 SERVER 配置（见下）。
- `ToiletNetwork.syncDimension(ServerLevel)`：快照广播（模块内部已自动调用）。

## 已实现（新）
- 物品「无限手套」：右键展开封闭式领域 / 蹲下右键展开开放式领域（半径×2）/ 已有领域时右键立即打响指。
- **打响指（必中）**：领域展开后每 `snapIntervalTicks`（默认 40t = 2s）自动结算一次，
  对**领域球内**每个生物独立掷 `snapKillChance`（默认 30%）概率，命中直接 forceKill（复用 wang_pei + kill 兜底）。
  AABB 粗筛后再做球面距离校验，**球外目标不结算**（效果只对领域内生效）。
  每个目标结算前先查 `SureHitNeutralizer.isNeutralized`，被中和则跳过该次必中并提示使用者。
- **灭建国人脸识别**：每次发动（展开领域或打响指）先按 `faceRecognitionFailChance`（默认 25%）掷一次；
  失败 → 本次术式完全不生效 + 手套追加 `faceRecognitionLockoutTicks`（默认 1600t = 80s）锁定冷却 + 提示「人脸识别未通过」；
  成功 → 照常发动 + 行动栏「欢迎回来，灭建国」+ 维度播报。概率设 0 = 关闭人脸识别。
- 溃散（到期/使用者离线/死亡/换维度）：removeSphere、清状态、广播同步、播溃散音效。
- SavedData 持久化（owner-keyed，数据名不变，旧存档里的额外标签被忽略）；状态只存领域参数与 nextSnapTick/kills。
- 自有网络：Forge SimpleChannel / NeoForge CustomPacketPayload+StreamCodec，快照含半径/开闭/kills/endTick。
- **已删除**：公厕实体 public_toilet、黄金巨蟒 golden_python、围观群众 spectator_mob 及其模型/渲染器/注册；
  「围观满 5 人社死」三分支（/kill、LAN disconnect、兜底秒杀）整套逻辑；硬控（骑乘/NoAi/缓慢）与受害者追踪。

## 配置项（`config/` 下的 SERVER 配置，段名 `gauntlet`）
| 键 | 默认 | 含义 |
| --- | --- | --- |
| durationTicks | 1200 | 领域持续时间（60s） |
| baseRadius | 12 | 领域基础半径；开放式 ×2 |
| cooldownTicks | 1200 | 手套冷却（展开与手动打响指共用） |
| snapIntervalTicks | 40 | 自动打响指结算间隔（2s） |
| snapKillChance | 30 | 每次结算对单个目标的抹去概率（%） |
| faceRecognitionFailChance | 25 | 灭建国人脸识别失败概率（%），0 = 关闭 |
| faceRecognitionLockoutTicks | 1600 | 人脸识别失败追加锁定（80s） |
| affectPlayers | true | 领域内玩家是否也会被抹去 |

## TODO（不影响编译与核心逻辑）
- 客户端结界覆层与「本领域已抹去 N 个目标」HUD（ClientToiletCache 已缓存快照，渲染未实现）。
- 打响指的表现美化：目前只有音效 + 系统播报，后续可加粒子/手臂动画。
- 与 intestine/sorcery 的联动钩子：暂无需求。
- 遗留资源：`shared/resources/assets/restaurant67/textures/entity/public_toilet.png` 与 `spectator_mob.png`
  已无任何代码引用（可删）；`golden_python.png` **不能删**——station 模块的黄金巨蟒渲染器仍在用。
- 旧的公厕 lang 键（`entity.restaurant67.public_toilet/golden_python/spectator_mob`、
  `message.restaurant67.toilet.shame_*`、`victim_gone`）已从 docs/lang/toilet.json 移除，
  shared lang 里若仍有残留，lead 合并时一并清掉。
