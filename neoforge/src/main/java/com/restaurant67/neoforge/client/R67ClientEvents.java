package com.restaurant67.neoforge.client;

import com.restaurant67.client.Table67Model;
import com.restaurant67.common.R67Constants;
import com.restaurant67.neoforge.R67EntityTypes;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;

/**
 * 客户端 MOD 总线事件：注册餐桌模型层与实体渲染器。
 */
@EventBusSubscriber(modid = R67Constants.MOD_ID, value = Dist.CLIENT,
        bus = EventBusSubscriber.Bus.MOD)
public final class R67ClientEvents {

    @SubscribeEvent
    public static void onRegisterLayerDefinitions(EntityRenderersEvent.RegisterLayerDefinitions event) {
        event.registerLayerDefinition(Table67Model.LAYER_LOCATION, Table67Model::createBodyLayer);
    }

    @SubscribeEvent
    public static void onRegisterRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(R67EntityTypes.TABLE_67.get(), Table67Renderer::new);
    }

    @SubscribeEvent
    public static void onRegisterKeyMappings(RegisterKeyMappingsEvent event) {
        event.register(R67Keybinds.FAST_CLOSE);
    }

    private R67ClientEvents() {
    }
}
