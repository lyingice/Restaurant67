package com.restaurant67.neoforge.station.client;

import com.restaurant67.common.R67Constants;
import com.restaurant67.neoforge.station.StationRegistries;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;

/**
 * 饥饿站台客户端 MOD 总线事件：注册平台模型层与实体渲染器。
 */
@EventBusSubscriber(modid = R67Constants.MOD_ID, value = Dist.CLIENT,
        bus = EventBusSubscriber.Bus.MOD)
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
