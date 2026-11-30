package com.restaurant67.forge.toilet;

import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.ModLoadingContext;
import net.minecraftforge.fml.config.ModConfig;

/**
 * 无限手套（原「扎啤石螺母」toilet 模块）入口。
 *
 * <p>包名沿用 toilet（跨文件引用多，不改包路径），显示名与机制整体改为「无限手套」。
 * lead 集成时只需在模组构造阶段调用 {@link #register(IEventBus)}：
 * 物品注册、创造栏注入、模块配置与网络通道全部在此接线。
 * 服务端 tick 驱动由 {@link ToiletEvents} 上的 @Mod.EventBusSubscriber 自动订阅，无需手动接线。
 * 本模块不修改任何共享注册类（R67Items/R67EntityTypes/R67Network 等）。
 *
 * <p>公厕设定已删除：本模块不再注册任何实体、模型与渲染器，领域必中改为「打响指」。
 */
public final class ToiletModule {

    private ToiletModule() {
    }

    /** 把本模块的全部注册挂到 MOD 总线。 */
    public static void register(IEventBus modBus) {
        ToiletItems.ITEMS.register(modBus);
        modBus.addListener(ToiletItems::onBuildCreativeTab);
        // 模块自带配置（不改 R67Config）：SERVER 类型与共享 COMMON 配置互不冲突
        // 显式命名，避免与 station 模块同为 SERVER 类型时抢占默认的 restaurant67-server.toml
        ModLoadingContext.get().registerConfig(ModConfig.Type.SERVER, ToiletConfig.SPEC,
                "restaurant67-gauntlet-server.toml");
        ToiletNetwork.register();
    }
}
