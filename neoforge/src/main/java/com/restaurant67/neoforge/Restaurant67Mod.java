package com.restaurant67.neoforge;

import com.restaurant67.common.R67Constants;
import com.restaurant67.neoforge.network.R67Network;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;

/**
 * Restaurant 67 的 NeoForge 1.21.1 入口。
 */
@Mod(Restaurant67Mod.MODID)
public final class Restaurant67Mod {

    public static final String MODID = R67Constants.MOD_ID;

    public Restaurant67Mod(IEventBus modEventBus, ModContainer container) {
        R67Items.ITEMS.register(modEventBus);
        R67Effects.EFFECTS.register(modEventBus);
        R67EntityTypes.ENTITY_TYPES.register(modEventBus);
        R67Blocks.BLOCKS.register(modEventBus);
        R67Sounds.SOUNDS.register(modEventBus);
        R67Tabs.TABS.register(modEventBus);

        container.registerConfig(ModConfig.Type.COMMON, R67Config.SPEC);

        // 注册领域同步网络负载（CustomPacketPayload / RegisterPayloadHandlersEvent）
        modEventBus.addListener(R67Network::register);

        // 事件监听由 DomainManager 上的 @EventBusSubscriber(modid=...) 自动注册到 GAME 总线，
        // 此处不再手动 register，避免重复触发。
    }
}
