package com.restaurant67.neoforge.tyrancy;

import com.restaurant67.common.R67Constants;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/**
 * 横行霸道 GAME 总线事件：服务端 tick 驱动与登出清理。
 */
@EventBusSubscriber(modid = R67Constants.MOD_ID, bus = EventBusSubscriber.Bus.GAME)
public final class TyrannyEvents {

    private TyrannyEvents() {
    }

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        TyrannyDomainManager.tickAll(event.getServer());
    }

    @SubscribeEvent
    public static void onPlayerLoggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            // 先还原蚁人化体型，避免领域在离线期间溃散后玩家以缩小状态重登
            if (player.getServer() != null) {
                TyrannyDomainManager.get(player.getServer()).restoreScaleOnLogout(player);
            }
            TyrannyViewManager.onLogout(player);
        }
    }
}
