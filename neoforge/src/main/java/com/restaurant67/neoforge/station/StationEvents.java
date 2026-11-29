package com.restaurant67.neoforge.station;

import com.restaurant67.common.R67Constants;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/**
 * 饥饿站台 GAME 总线事件：服务端 tick 驱动与登录补传送/同步。
 */
@EventBusSubscriber(modid = R67Constants.MOD_ID, bus = EventBusSubscriber.Bus.GAME)
public final class StationEvents {

    private StationEvents() {
    }

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        StationManager.tickAll(event.getServer());
    }

    @SubscribeEvent
    public static void onPlayerLoggedIn(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            StationManager.get(player.getServer()).handleLogin(player);
        }
    }
}
