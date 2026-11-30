package com.restaurant67.neoforge.toilet;

import com.restaurant67.common.R67Constants;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/**
 * toilet 模块 GAME 总线事件：服务端每 tick 末尾驱动所有维度的无限手套领域。
 * 注解自动订阅，lead 无需手动 register。
 */
@EventBusSubscriber(modid = R67Constants.MOD_ID)
public final class ToiletEvents {

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        ToiletDomainManager.tickAll(event.getServer());
    }

    private ToiletEvents() {
    }
}
