package com.restaurant67.neoforge;

import com.restaurant67.neoforge.intestine.IntestineDimension;
import com.restaurant67.neoforge.intestine.IntestineManager;
import com.restaurant67.neoforge.network.R67Network;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.EntityTeleportEvent;
import net.neoforged.neoforge.event.entity.EntityTravelToDimensionEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.level.ExplosionEvent;
import net.neoforged.neoforge.event.level.PistonEvent;

import java.util.Optional;
import java.util.UUID;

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

    /**
     * #9 挖掘拦截：领域球形范围内的方块默认禁止破坏。
     *
     * <p>创造模式玩家且 {@code barrierBreakableCreative=true} 时放行；若破坏的是结界方块，
     * 从管理列表移除并触发 {@link BarrierBreakEvent} 供后续机制使用。
     * 生存模式始终不可破。
     */
    @SubscribeEvent
    public static void onBlockBreak(BlockEvent.BreakEvent event) {
        if (!(event.getLevel() instanceof ServerLevel level)) {
            return;
        }
        DomainManager manager = DomainManager.get(level);
        // 结界块可能略超出领域球（壳厚度），优先按管理列表识别归属；
        // 主模块壳查 DomainManager，模块壳查 ModuleBarrierShells
        boolean barrierBlock = event.getState().is(R67Blocks.DOMAIN_BARRIER_67.get());
        UUID barrierOwner = barrierBlock ? manager.findBarrierOwner(event.getPos()) : null;
        if (barrierBlock && barrierOwner == null) {
            barrierOwner = ModuleBarrierShells.findBarrierOwner(level, event.getPos());
        }
        if (barrierOwner == null && !manager.isSealed(level, event.getPos())
                && !SealedRegions.isSealed(level, event.getPos())) {
            return;
        }
        Player player = event.getPlayer();
        boolean creativeAllowed = player != null && player.isCreative()
                && R67Config.BARRIER_BREAKABLE_CREATIVE.get();
        if (!creativeAllowed) {
            event.setCanceled(true);
            return;
        }
        // 创造模式放行；仅结界方块本身需要从领域管理中移除并广播事件
        if (barrierOwner != null || barrierBlock) {
            judgeBarrierBroken(level, event.getPos(), player, manager,
                    barrierOwner != null ? barrierOwner : manager.findDomainOwnerAt(event.getPos()));
        }
    }

    /** 处理结界方块被创造模式玩家破坏：更新管理列表并发送自定义事件。 */
    private static void judgeBarrierBroken(ServerLevel level, BlockPos pos, Player breaker,
                                           DomainManager manager, UUID owner) {
        manager.onBarrierBroken(level, pos);
        if (owner != null) {
            // NeoForge GAME 总线：供后续机制（如 #25 完整度）监听
            NeoForge.EVENT_BUS.post(new BarrierBreakEvent(
                    level, pos, breaker.getUUID(), owner));
        }
    }

    /** 挖掘速度归零：非创造放行情形下，客户端/服务端都不会累积破坏进度。 */
    @SubscribeEvent
    public static void onBreakSpeed(PlayerEvent.BreakSpeed event) {
        Optional<BlockPos> target = event.getPosition();
        if (target.isEmpty()) {
            return;
        }
        if (!(event.getEntity().level() instanceof ServerLevel level)) {
            return;
        }
        DomainManager manager = DomainManager.get(level);
        boolean barrierBlock = event.getState().is(R67Blocks.DOMAIN_BARRIER_67.get());
        boolean barrierOwned = barrierBlock && (manager.findBarrierOwner(target.get()) != null
                || ModuleBarrierShells.findBarrierOwner(level, target.get()) != null);
        boolean sealed = manager.isSealed(level, target.get())
                || barrierOwned
                || SealedRegions.isSealed(level, target.get());
        if (!sealed) {
            return;
        }
        Player player = event.getEntity();
        boolean creativeAllowed = player.isCreative()
                && R67Config.BARRIER_BREAKABLE_CREATIVE.get();
        if (!creativeAllowed) {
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
        if (manager.activeDomains().isEmpty() && !SealedRegions.hasAny(level)) {
            return;
        }
        event.getAffectedBlocks().removeIf(pos -> manager.isSealed(level, pos) || SealedRegions.isSealed(level, pos));
    }

    /** 传送拦截：从领域内传送到领域外视为越界逃脱，直接取消。 */
    @SubscribeEvent
    public static void onEntityTeleport(EntityTeleportEvent event) {
        Entity entity = event.getEntity();
        if (!(entity.level() instanceof ServerLevel level)) {
            return;
        }
        DomainManager manager = DomainManager.get(level);
        boolean fromInside = manager.isInsideAnyDomain(entity.getX(), entity.getY(), entity.getZ())
                || SealedRegions.contains(level, entity.getX(), entity.getY(), entity.getZ());
        boolean toInside = manager.isInsideAnyDomain(event.getTargetX(), event.getTargetY(), event.getTargetZ())
                || SealedRegions.contains(level, event.getTargetX(), event.getTargetY(), event.getTargetZ());
        if (fromInside && !toInside) {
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
        // 横行霸道蚁人化：领域内被吞入宿主肠道属于机制传送，放行；其余跨维度仍拦截
        if (entity instanceof ServerPlayer player
                && event.getDimension().equals(IntestineDimension.INTESTINE)
                && IntestineManager.get(level).getHostUuid(player) != null) {
            return;
        }
        if (DomainManager.get(level).isInsideAnyDomain(entity.getX(), entity.getY(), entity.getZ())
                || SealedRegions.contains(level, entity.getX(), entity.getY(), entity.getZ())) {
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
                || manager.isSealed(level, event.getFaceOffsetPos())
                || SealedRegions.isSealed(level, event.getPos())
                || SealedRegions.isSealed(level, event.getFaceOffsetPos())) {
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
