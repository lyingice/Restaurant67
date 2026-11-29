# 横行霸道（tyranny）模块

> EXPANSION §B。双版本镜像：com.restaurant67.forge.tyrancy / com.restaurant67.neoforge.tyrancy。
> 用户决策 2026-11-29：先跳过「缩小使用者体型」（不引入 Pehkui/Mixin），代码内留 TODO。

## 集成入口（lead）
- Restaurant67Mod 构造器调用 `TyrannyMod.register(modBus)`（物品 DeferredRegister + 自有网络）。
- 服务端 tick / 登出清理 / 创造页签由本包 @Mod.EventBusSubscriber（Neo @EventBusSubscriber）自动注册。
- lang 片段：docs/lang/tyranny.json（lead 合并进 shared/lang）。
- 资源：shared/resources/assets/restaurant67/models/item/tyranny_talisman.json + textures/item/tyranny_talisman.png（均为新增）。

## 物品 tyranny_talisman
stacksTo(1)、EPIC、常驻附魔光效（isFoil）。use() 服务端分支：
1. VIEWING 态：右键循环 第一人称→第三人称→回肠道；蹲下右键彻底退出。
2. 肠道内：右键 enterViewing(宿主)；蹲下右键彻底退出（exitBody + 溃散）。
3. 有活跃领域：右键 TyrannyTargeting.findTarget(32格) → IntestineManager.enterBody；蹲下右键手动溃散。
4. 无领域：deploy（蹲下=开放式半径32无结界；普通=封闭式半径16，SealedRegions type="tyranny"）。

## 必中（自身）
速度 II 60 秒，施加前查 SureHitNeutralizer.isNeutralized(自身)；被中和则不加速并提示。
TODO：缩小体型（deploy 缩小 / collapse 还原，两处已留注释）。

## TyrannyDomainManager（SavedData，owner-keyed，主世界数据槽 restaurant67_tyranny）
- deploy/collapse/collapseOwner/tickAll；存续 60s；老板死亡/离线/换维度即溃散
  （有肠道绑定的合法维度转移豁免）。
- 溃散：移除结界球 → 还原速度 → TyrannyViewManager.onCollapse（还原 GameType/相机，若在肠道强制 exitBody）→ 物品冷却 60s。

## TyrannyViewManager（运行期，不持久化）
态 NONE/INTESTINE/VIEWING；记录原 GameType、肠道返回坐标、宿主 UUID、当前视角。
- enterViewing：传送玩家到宿主维度宿主坐标（teleportTo）、设 SPECTATOR、发 TyrannyViewPacket(hostId, 0)。
- cycle：第一→第三→returnToIntestine（传回返回坐标、还原 GameType、相机还原）。
- fullExit / onCollapse / onLogout。

## 网络
TyrannyViewPacket（S2C：int entityId, int perspective；entityId=-1 还原相机）。
Forge SimpleChannel "restaurant67:tyranny"；Neo CustomPacketPayload "restaurant67:tyranny_view" + StreamCodec。
客户端 TyrannyClientEvents.handleView：Minecraft.setCameraEntity + options.setCameraType（仅客户端加载）。

## 已知 TODO
- 缩小体型（用户决策跳过）。
- 相机细节：宿主实体跨维度同步到客户端有延迟时首包可能取不到实体（暂不绑定，可后续补重试/补包）。
