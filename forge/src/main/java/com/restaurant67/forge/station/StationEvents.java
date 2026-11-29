package com.restaurant67.forge.station;

import com.restaurant67.common.R67Constants;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * 饥饿站台 GAME 总线事件：服务端 tick 驱动与登录补传送/同步。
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
}
