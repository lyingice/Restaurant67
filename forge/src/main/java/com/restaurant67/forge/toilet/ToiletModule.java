package com.restaurant67.forge.toilet;

import com.restaurant67.forge.toilet.client.ToiletClientSetup;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.DistExecutor;

/**
 * 扎啤石螺母（toilet，EXPANSION §F）模块入口。
 *
 * <p>lead 集成时只需在模组构造阶段调用 {@link #register(IEventBus)}：
 * 物品/实体注册、实体属性、创造栏注入、网络通道与客户端渲染器全部在此接线。
 * 服务端 tick 驱动由 {@link ToiletEvents} 上的 @Mod.EventBusSubscriber 自动订阅，无需手动接线。
 * 本模块不修改任何共享注册类（R67Items/R67EntityTypes/R67Network 等）。
 */
public final class ToiletModule {

    private ToiletModule() {
    }

    /** 把本模块的全部注册挂到 MOD 总线。 */
    public static void register(IEventBus modBus) {
        ToiletItems.ITEMS.register(modBus);
        ToiletEntityTypes.ENTITY_TYPES.register(modBus);
        modBus.addListener(ToiletEntityTypes::onAttributeCreate);
        modBus.addListener(ToiletItems::onBuildCreativeTab);
        ToiletNetwork.register();
        // 客户端渲染器注册：DistExecutor 保证专用服务器不加载客户端类
        DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> ToiletClientSetup.register(modBus));
    }
}
