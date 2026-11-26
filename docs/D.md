# 方案D：结界封闭（非破坏包裹）实现规格

目标：防挖底/挖墙逃脱；方块**本体不变**，域内临时"结界化"（机制不可破坏+视觉结界），溃散即恢复。不用替换方块（避免BE/作物丢失），不用大面积Mixin。

## 1. 服务器机制封禁（事件，本体不变）
DomainManager 增 `isSealed(ServerLevel,BlockPos)`：该维度任一活跃领域球形包含pos。
事件（Forge包名 net.minecraftforge.event.*；NeoForge net.neoforged.neoforge.event.*）：
- `BlockEvent.BreakEvent`：sealed→setCanceled(true)（含创造）。
- `PlayerEvent.BreakSpeed`：sealed→setNewSpeed(0)。
- `ExplosionEvent.Detonate`：从 getAffectedBlocks() 移除 sealed 的pos（防炸开洞）。
- `EntityTeleportEvent`（末影珍珠/紫颂果/跨维度）：若实体在域内且目标在域外→cancel（防传送逃）。
- 活塞 `BlockEvent.PistonMoveEvent`（若存在）：sealed→cancel（可选）。
方块状态从不修改 → 溃散无需还原方块，天然恢复。

## 2. 领域区域同步到客户端
新增网络包 `DomainSyncPacket`：携带当前所有活跃领域（dimension字符串、cx/cy/cz、radius、open、endTick）。
- 发送时机：deploy/collapse 后向该维度玩家发；玩家登录时发全量。
- 客户端 `ClientDomainCache` 保存列表，供覆层渲染与（可选）破坏预测。
- Forge SimpleChannel / NeoForge 自定义payload（RegisterPayloadHandlersEvent）按版本实现。

## 3. 客户端结界覆层渲染（无Mixin）
`RenderLevelStageEvent`（AFTER_SOLID 或 AFTER_TRANSLUCENT）：
- 由 ClientDomainCache 计算"内部暴露面"缓存：域内实心且至少一个邻格为空气的pos（地板/墙/顶），缓存于同步到达时重建（区块变化可懒重建）。
- 对缓存pos用不透明黑结界贴图绘制**微膨胀(±0.002)立方体**覆盖原方块视觉（避免z-fight），RenderType 用 entitySolid/固体贴图。
- 外壳仍用现有真实结界方块（空气格），地下不可见部分不需覆层。
- 只渲染渲染距离内/视锥内pos，控制开销。
- 溃散/同步清除后缓存清空→恢复原视觉。

## 4. 门禁
:forge:build 与 :neoforge:build 均 SUCCESSFUL。不改 common 纯Java约束（同步数据可用纯Java记录类放common）。注释简体中文。
