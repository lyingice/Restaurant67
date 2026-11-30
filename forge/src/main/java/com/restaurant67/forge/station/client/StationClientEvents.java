package com.restaurant67.forge.station.client;

import com.restaurant67.common.R67Constants;
import com.restaurant67.forge.station.StationRegistries;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * 饥饿站台客户端 MOD 总线事件：注册平台/黄金巨蟒的模型层与实体渲染器。
 */
@Mod.EventBusSubscriber(modid = R67Constants.MOD_ID, value = Dist.CLIENT,
        bus = Mod.EventBusSubscriber.Bus.MOD)
public final class StationClientEvents {

    private StationClientEvents() {
    }

    @SubscribeEvent
    public static void onRegisterLayerDefinitions(EntityRenderersEvent.RegisterLayerDefinitions event) {
        event.registerLayerDefinition(FoodPlatformModel.LAYER_LOCATION, FoodPlatformModel::createBodyLayer);
        event.registerLayerDefinition(StationGoldenPythonModel.LAYER_LOCATION,
                StationGoldenPythonModel::createBodyLayer);
        event.registerLayerDefinition(StationStrawberryTowerModel.LAYER_LOCATION,
                StationStrawberryTowerModel::createBodyLayer);
        event.registerLayerDefinition(StationPlateModel.LAYER_LOCATION,
                StationPlateModel::createBodyLayer);
    }

    @SubscribeEvent
    public static void onRegisterRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(StationRegistries.FOOD_PLATFORM.get(), FoodPlatformRenderer::new);
        event.registerEntityRenderer(StationRegistries.STATION_GOLDEN_PYTHON.get(),
                StationGoldenPythonRenderer::new);
        event.registerEntityRenderer(StationRegistries.STATION_STRAWBERRY_TOWER.get(),
                StationStrawberryTowerRenderer::new);
        event.registerEntityRenderer(StationRegistries.STATION_PLATE.get(),
                StationPlateRenderer::new);
    }
}