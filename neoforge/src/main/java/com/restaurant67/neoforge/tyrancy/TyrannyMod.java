package com.restaurant67.neoforge.tyrancy;

import com.restaurant67.neoforge.tyrancy.network.TyrannyNetwork;
import net.neoforged.bus.api.IEventBus;

/**
 * 横行霸道模块入口（EXPANSION §B）。
 *
 * <p>lead 集成时在 Restaurant67Mod 构造器调用 {@link #register(IEventBus)}。
 * 服务端 tick、创造页签与登出清理由本包内 @EventBusSubscriber 自动注册，
 * 无需 lead 额外接线。
 */
public final class TyrannyMod {

    private TyrannyMod() {
    }

    /** 注册本模块的物品 DeferredRegister 与自有网络负载。 */
    public static void register(IEventBus modBus) {
        TyrannyRegistry.ITEMS.register(modBus);
        modBus.addListener(TyrannyNetwork::register);
    }
}
