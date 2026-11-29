package com.restaurant67.forge.sorcery;

import com.restaurant67.common.R67Constants;
import net.minecraft.server.MinecraftServer;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * 奇异法术 GAME 总线事件：服务端每 tick 末尾驱动领域管理器与
 * 加速消化状态机（空腹到点恢复 AI）。自动注册，无需 lead 接线。
 */
@Mod.EventBusSubscriber(modid = R67Constants.MOD_ID)
public final class SorceryEvents {

    @SubscribeEvent
    public static void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase == TickEvent.Phase.END) {
            MinecraftServer server = event.getServer();
            SorceryDomainManager.tickAll(server);
            SorceryDigestData.tickAll(server);
        }
    }

    private SorceryEvents() {
    }
}
