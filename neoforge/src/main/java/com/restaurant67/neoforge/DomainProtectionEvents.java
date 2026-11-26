package com.restaurant67.neoforge;

import com.restaurant67.neoforge.network.R67Network;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityTeleportEvent;
import net.neoforged.neoforge.event.entity.EntityTravelToDimensionEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.level.ExplosionEvent;
import net.neoforged.neoforge.event.level.PistonEvent;

import java.util.Optional;

/**
 * 方案D：服务器侧“结界封闭”事件拦截与领域同步触发。
 *
 * <p>只取消/阻止操作，从不修改方块状态，因此领域溃散后无需还原世界。
 * 覆盖挖掘、爆炸、传送、活塞与跨维度逃离；并在登录/换维度/重生时下发全量领域同步。
 */
@EventBusSubscriber(modid = Restaurant67Mod.MODID)
public final class DomainProtectionEvents {

    private DomainProtectionEvents() {
    }

    /** 挖掘拦截：领域球形范围内的方块禁止破坏（含创造模式）。 */
    @SubscribeEvent
    public static void onBlockBreak(BlockEvent.BreakEvent event) {
        if (!(event.getLevel() instanceof ServerLevel level)) {
            return;
        }
        if (DomainManager.get(level).isSealed(level, event.getPos())) {
            event.setCanceled(true);
        }
    }

    /** 挖掘速度归零：客户端/服务端都不会累积破坏进度。 */
    @SubscribeEvent
    public static void onBreakSpeed(PlayerEvent.BreakSpeed event) {
        Optional<BlockPos> target = event.getPosition();
        if (target.isEmpty()) {
            return;
        }
        if (!(event.getEntity().level() instanceof ServerLevel level)) {
            return;
        }
        if (DomainManager.get(level).isSealed(level, target.get())) {
            event.setNewSpeed(0.0F);
        }
    }

    /** 爆炸拦截：把封禁方块从爆炸影响列表中移除，防止炸开缺口。 */
    @SubscribeEvent
    public static void onExplosionDetonate(ExplosionEvent.Detonate event) {
        if (!(event.getLevel() instanceof ServerLevel level)) {
            return;
        }
        DomainManager manager = DomainManager.get(level);
        if (manager.activeDomains().isEmpty()) {
            return;
        }
        event.getAffectedBlocks().removeIf(pos -> manager.isSealed(level, pos));
    }

    /** 传送拦截：从领域内传送到领域外视为越界逃脱，直接取消。 */
    @SubscribeEvent
    public static void onEntityTeleport(EntityTeleportEvent event) {
        Entity entity = event.getEntity();
        if (!(entity.level() instanceof ServerLevel level)) {
            return;
        }
        DomainManager manager = DomainManager.get(level);
        if (manager.isInsideAnyDomain(entity.getX(), entity.getY(), entity.getZ())
                && !manager.isInsideAnyDomain(
                        event.getTargetX(), event.getTargetY(), event.getTargetZ())) {
            event.setCanceled(true);
        }
    }

    /** 跨维度拦截：领域内实体不允许通过传送门/指令跨维度逃离。 */
    @SubscribeEvent
    public static void onTravelToDimension(EntityTravelToDimensionEvent event) {
        Entity entity = event.getEntity();
        if (!(entity.level() instanceof ServerLevel level)) {
            return;
        }
        if (DomainManager.get(level).isInsideAnyDomain(entity.getX(), entity.getY(), entity.getZ())) {
            event.setCanceled(true);
        }
    }

    /** 活塞拦截：活塞本体或推动目标位于封禁区域时阻止移动，防止顶开缺口。 */
    @SubscribeEvent
    public static void onPistonPre(PistonEvent.Pre event) {
        if (!(event.getLevel() instanceof ServerLevel level)) {
            return;
        }
        DomainManager manager = DomainManager.get(level);
        if (manager.isSealed(level, event.getPos())
                || manager.isSealed(level, event.getFaceOffsetPos())) {
            event.setCanceled(true);
        }
    }

    /** 玩家登录：下发全量领域快照。 */
    @SubscribeEvent
    public static void onPlayerLoggedIn(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            R67Network.syncFullTo(player);
        }
    }

    /** 玩家换维度：目标维度可能已有领域，重新下发全量。 */
    @SubscribeEvent
    public static void onPlayerChangedDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            R67Network.syncFullTo(player);
        }
    }

    /** 玩家重生：维度/位置变化后重新下发全量。 */
    @SubscribeEvent
    public static void onPlayerRespawn(PlayerEvent.PlayerRespawnEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            R67Network.syncFullTo(player);
        }
    }
}
