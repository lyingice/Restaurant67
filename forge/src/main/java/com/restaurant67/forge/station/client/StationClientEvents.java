package com.restaurant67.forge.station.client;

import com.restaurant67.common.R67Constants;
import com.restaurant67.forge.station.StationRegistries;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * 饥饿站台客户端 MOD 总线事件：注册平台模型层与实体渲染器。
 */
@Mod.EventBusSubscriber(modid = R67Constants.MOD_ID, value = Dist.CLIENT,
        bus = Mod.EventBusSubscriber.Bus.MOD)
public final class StationClientEvents {

    private StationClientEvents() {
    }

    @SubscribeEvent
    public static void onRegisterLayerDefinitions(EntityRenderersEvent.RegisterLayerDefinitions event) {
        event.registerLayerDefinition(FoodPlatformModel.LAYER_LOCATION, FoodPlatformModel::createBodyLayer);
    }

    @SubscribeEvent
    public static void onRegisterRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(StationRegistries.FOOD_PLATFORM.get(), FoodPlatformRenderer::new);
    }
}
