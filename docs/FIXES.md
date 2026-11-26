# Restaurant67 审查修复规格（P1 必修 + 关键 P2；两版一致实施）

依据 reviewer 审查。Forge 与 NeoForge 两层须实施**完全一致**的业务逻辑。修改后各自重建通过。

## Fix A — 全局 owner 唯一性（P1-1，必修）
问题：`active` 每维度一份，`hasActive`/`deploy` 只查当前维度 → 玩家跨维度可再展开，违背"每玩家至多1个"。
方案：
- `DomainManager` 增静态 `hasActiveGlobal(MinecraftServer server, UUID owner)`：遍历 `server.getAllLevels()`，任一 `get(level).hasActive(owner)` 为真即返回真。
- `BusinessLicenseItem.use` 的活跃判定改用 `hasActiveGlobal(serverPlayer.getServer(), uuid)`。
- `deploy` 内也加全局判定兜底。
- `MAX_ACTIVE` 仍为单维度安全上限（默认8），与全局唯一性互不冲突。

## Fix B — 捕获集 + NoAi 冻结 + 锚定（P1-2/3/4，必修，通用控制核心）
问题：navigation.stop 对末影龙相位AI无效；END清零速度下tick被boss AI覆盖；龙/凋灵 addEffect 返回false（效果免疫）；非Mob免疫实体失控；击退推出范围即脱控。
方案（捕获-冻结-还原模型）：
- `DomainManager` 增字段：
  - `Map<UUID, Set<UUID>> capturedByOwner`（owner→被控实体UUID集）
  - `Map<UUID, Boolean> noAiBackup`（实体UUID→冻结前的 NoAi 原值）
  - 二者随 SavedData 序列化（ListTag/CompoundTag）。
- `controlEntities`：扫描半径内合格实体（豁免逻辑不变），对每个：
  - 若未捕获：记入 `capturedByOwner[owner]`；若 `instanceof Mob mob`：`noAiBackup.put(uuid, mob.isNoAi())` 后 `mob.setNoAi(true)`。
  - 效果层照旧（diner_67+虚弱+发光，阈值刷新）。
- **每 tick 对"已捕获实体"持续强制**（不止半径内）：按UUID `level.getEntity(uuid)` 解析；存活则 `setTarget(null)`、`getNavigation().stop()`、`setDeltaMovement(Vec3.ZERO)`、`setAggressive(false)`、保持 NoAi=true、刷新效果。这样被击退/位移的实体仍被冻结 pacify（锚定=持续压制，无需拉回）。
  - 非 Mob 的 LivingEntity：每 tick `setDeltaMovement(Vec3.ZERO)`（不依赖效果），保证免疫实体也被定身。
  - 实体死亡/移除：从 captured 与 noAiBackup 移除（无需还原）。
- 半径扫描仍每 tick 跑，把**新进入**的合格实体纳入捕获。
- `collapse`：对该 owner 的 captured 实体逐个**还原**：`Mob.setNoAi(noAiBackup.getOrDefault(uuid,false))`；移除我们施加的 diner_67/虚弱/发光（`removeEffect`）；清 captured/noAiBackup。播放音效/冷却照旧。
- `load` 恢复后：对 captured 中可解析的 Mob 重新 `setNoAi(true)`（保持冻结）。
- 注意：NoAi 会停掉实体自身AI（含受击反应），这是"定身"的预期代价；崩溃/退出时 owner 领域溃散会还原。玩家退出导致 OWNER_GONE 溃散须确保还原所有捕获实体。

## Fix C — 受害者侧禁武（P2-1，必修，餐厅全面禁武）
- `onLivingAttack`/`onLivingHurt`：除攻击者在领域内取消/归零外，**受害者 `event.getEntity()` 在领域内**也取消/归零。餐厅内任何生物不得施暴也不得被打（保护正在吃饭的生物）。
- 用 `isInsideActiveDomain` 判定双方。

## Fix D — 冷却持久化（P2-2，必修，硬约束）
问题：ItemCooldowns 不写玩家NBT，退出重连绕过冷却。
方案：
- `DomainManager` 增 `Map<UUID, Long> cooldownUntil`（owner→全局gameTime截止），随 SavedData 序列化。统一存于 **overworld** 的 manager（`server.overworld()`），保证跨维度/重连一致。
- `collapse`：`overworldManager.cooldownUntil.put(owner, now + COOLDOWN_TICKS)`（now=全局gameTime）；同时保留 vanilla `addCooldown` 用于物品UI冷却 overlay。
- `BusinessLicenseItem.use`：先查 `server.overworld()` manager 的 `cooldownUntil.get(uuid)`，若 `> level.getGameTime()` → 提示剩余秒数（用截止tick换算，准确，Fix P2-5）并拒绝。
- 提供 `getCooldownRemaining(server, uuid)` 辅助。

## Fix E — 次要项
- P2-3：`deploy` 区分"已有领域"与"维度满员"。满员时 use 提示新 lang 键 `message.restaurant67.domain_full`（zh:"这条街的67餐厅太多了，换个地方再开" / en:"Too many restaurants in this dimension"）。新增 lang 键到 zh_cn/en_us。
- P2-5：冷却剩余秒数由 `cooldownUntil - gameTime` 换算（已含在 Fix D）。
- P2-7：`isInsideActiveDomain`/`containsInside` 加 `active.isEmpty()` 短路；`tickAll` 可跳过空 manager（性能优化，低风险）。
- P2-8：SPEC 的 maxActive 范围描述统一为 1..64。
- P2-4：**保留** `entity_type`(单数,1.21.1用) 与 `entity_types`(复数,1.20.1用) 两目录——双版本各取所需，勿删（reviewer 仅按1.20.1判断有误）。
- P2-6：效果刷新避免抢占其它模组同类效果——刷新条件改为"缺失 或 剩余<阈值"，不再因 amplifier 低而覆盖长时长外部效果（自家 diner 始终刷新；虚弱/发光仅在缺失/短剩余时补）。

## 门禁
- Forge：`./gradlew :forge:build`（离线优先）→ BUILD SUCCESSFUL。
- NeoForge：`./gradlew :neoforge:build` → BUILD SUCCESSFUL。
- 两版逻辑一致；common 仍纯Java（如需新增纯数据可放 common，但捕获/NoAi等MC状态留在加载器层）。
- 不改 gradle；注释简体中文。
