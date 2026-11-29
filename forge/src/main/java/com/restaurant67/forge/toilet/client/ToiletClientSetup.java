package com.restaurant67.forge.toilet.client;

import com.restaurant67.forge.toilet.GoldenPythonEntity;
import com.restaurant67.forge.toilet.PublicToiletEntity;
import com.restaurant67.forge.toilet.SpectatorMobEntity;
import com.restaurant67.forge.toilet.ToiletEntityTypes;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.eventbus.api.IEventBus;

/**
 * toilet 模块客户端 MOD 总线接线：模型层与实体渲染器。
 * 由 ToiletModule.register 在 Dist.CLIENT 分支内调用，专用服务器不加载本类。
 */
public final class ToiletClientSetup {

    private ToiletClientSetup() {
    }

    public static void register(IEventBus modBus) {
        modBus.addListener(ToiletClientSetup::onRegisterLayers);
        modBus.addListener(ToiletClientSetup::onRegisterRenderers);
    }

    private static void onRegisterLayers(EntityRenderersEvent.RegisterLayerDefinitions event) {
        event.registerLayerDefinition(ToiletBoxModel.TOILET_LAYER, ToiletBoxModel::createToiletLayer);
        event.registerLayerDefinition(ToiletBoxModel.PYTHON_LAYER, ToiletBoxModel::createPythonLayer);
        event.registerLayerDefinition(ToiletBoxModel.SPECTATOR_LAYER, ToiletBoxModel::createSpectatorLayer);
    }

    private static void onRegisterRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(ToiletEntityTypes.PUBLIC_TOILET.get(),
                ctx -> new ToiletEntityRenderer<PublicToiletEntity>(ctx, ToiletBoxModel.TOILET_LAYER,
                        ToiletEntityRenderer.entityTexture("public_toilet")));
        event.registerEntityRenderer(ToiletEntityTypes.GOLDEN_PYTHON.get(),
                ctx -> new ToiletEntityRenderer<GoldenPythonEntity>(ctx, ToiletBoxModel.PYTHON_LAYER,
                        ToiletEntityRenderer.entityTexture("golden_python")));
        event.registerEntityRenderer(ToiletEntityTypes.SPECTATOR_MOB.get(),
                ctx -> new ToiletEntityRenderer<SpectatorMobEntity>(ctx, ToiletBoxModel.SPECTATOR_LAYER,
                        ToiletEntityRenderer.entityTexture("spectator_mob")));
    }
}
