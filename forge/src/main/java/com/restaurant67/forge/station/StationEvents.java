package com.restaurant67.forge.station;

import com.restaurant67.common.R67Constants;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * 饥饿站台 GAME 总线事件：服务端 tick 驱动、登录补传送/同步，以及楼层权限拦截。
 */
@Mod.EventBusSubscriber(modid = R67Constants.MOD_ID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class StationEvents {

    private StationEvents() {
    }

    @SubscribeEvent
    public static void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        StationManager.tickAll(event.getServer());
    }

    @SubscribeEvent
    public static void onPlayerLoggedIn(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            StationManager.get(player.getServer()).handleLogin(player);
        }
    }

    /** 换维度后补发站台状态（sorcery GUI 的专属选项按维度显示）。 */
    @SubscribeEvent
    public static void onPlayerChangedDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            StationNetwork.syncTo(player);
        }
    }

    /**
     * 需求 1：越层破坏方块拦截。
     *
     * <p>只作用于站台塔楼内部；老板本人与管理员（权限 2）放行，其余玩家只能动自己楼层的方块。
     */
    @SubscribeEvent
    public static void onBlockBreak(BlockEvent.BreakEvent event) {
        if (!(event.getLevel() instanceof ServerLevel level)) {
            return;
        }
        Player player = event.getPlayer();
        if (StationManager.mayModifyBlock(level, player, event.getPos())) {
            return;
        }
        event.setCanceled(true);
        if (player instanceof ServerPlayer serverPlayer) {
            serverPlayer.displayClientMessage(
                    Component.translatable("message.restaurant67.station.floor_denied"), true);
        }
    }

    /** 需求 1：越层放置方块拦截（同上规则）。 */
    @SubscribeEvent
    public static void onBlockPlace(BlockEvent.EntityPlaceEvent event) {
        if (!(event.getLevel() instanceof ServerLevel level)) {
            return;
        }
        Entity entity = event.getEntity();
        if (!(entity instanceof Player player)) {
            return;
        }
        if (StationManager.mayModifyBlock(level, player, event.getPos())) {
            return;
        }
        event.setCanceled(true);
        if (player instanceof ServerPlayer serverPlayer) {
            serverPlayer.displayClientMessage(
                    Component.translatable("message.restaurant67.station.floor_denied"), true);
        }
    }
}
