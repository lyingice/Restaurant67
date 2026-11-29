package com.restaurant67.neoforge.sorcery.client;

import com.restaurant67.common.R67Constants;
import com.restaurant67.neoforge.sorcery.SorceryRegistry;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;

/**
 * 客户端 MOD 总线事件：注册传送门渲染器（空渲染，视觉由服务端粒子表现）。
 */
@EventBusSubscriber(modid = R67Constants.MOD_ID, value = Dist.CLIENT,
        bus = EventBusSubscriber.Bus.MOD)
public final class SorceryClientEvents {

    @SubscribeEvent
    public static void onRegisterRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(SorceryRegistry.SORCERY_PORTAL.get(), SorceryPortalRenderer::new);
    }

    private SorceryClientEvents() {
    }
}
