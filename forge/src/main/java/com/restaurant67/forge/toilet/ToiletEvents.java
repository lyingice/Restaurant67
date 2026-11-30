package com.restaurant67.forge.toilet;

import com.restaurant67.common.R67Constants;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * toilet 模块 GAME 总线事件：服务端每 tick 末尾驱动所有维度的无限手套领域。
 * 注解自动订阅，lead 无需手动 register。
 */
@Mod.EventBusSubscriber(modid = R67Constants.MOD_ID)
public final class ToiletEvents {

    @SubscribeEvent
    public static void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase == TickEvent.Phase.END) {
            ToiletDomainManager.tickAll(event.getServer());
        }
    }

    private ToiletEvents() {
    }
}
