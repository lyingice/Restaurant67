package com.restaurant67.neoforge.sorcery;

import com.restaurant67.neoforge.sorcery.network.SorceryNetwork;
import net.neoforged.bus.api.IEventBus;

/**
 * 奇异法术模块入口（EXPANSION §E）。
 *
 * <p>lead 集成时在 Restaurant67Mod 构造器调用 {@link #register(IEventBus)}。
 * 客户端渲染器、服务端 tick 与创造页签事件由本包内 @EventBusSubscriber 自动注册，
 * 无需 lead 额外接线。
 */
public final class SorceryMod {

    private SorceryMod() {
    }

    /** 注册本模块的物品/实体/效果 DeferredRegister 与自有网络负载。 */
    public static void register(IEventBus modBus) {
        SorceryRegistry.ITEMS.register(modBus);
        SorceryRegistry.ENTITY_TYPES.register(modBus);
        SorceryEffects.EFFECTS.register(modBus);
        modBus.addListener(SorceryNetwork::register);
    }
}
