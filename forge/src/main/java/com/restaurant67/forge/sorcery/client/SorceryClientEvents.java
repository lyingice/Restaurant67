package com.restaurant67.forge.sorcery.client;

import com.restaurant67.common.R67Constants;
import com.restaurant67.forge.sorcery.SorceryRegistry;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * 客户端 MOD 总线事件：注册传送门渲染器（空渲染，视觉由服务端粒子表现）。
 */
@Mod.EventBusSubscriber(modid = R67Constants.MOD_ID, value = Dist.CLIENT,
        bus = Mod.EventBusSubscriber.Bus.MOD)
public final class SorceryClientEvents {

    @SubscribeEvent
    public static void onRegisterRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(SorceryRegistry.SORCERY_PORTAL.get(), SorceryPortalRenderer::new);
    }

    private SorceryClientEvents() {
    }
}
