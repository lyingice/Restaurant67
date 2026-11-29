package com.restaurant67.neoforge.intestine;

import com.restaurant67.common.R67Constants;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.registries.RegisterEvent;

/**
 * 肠道模块入口（NeoForge 1.21.1）。
 *
 * <p>lead 集成：在 Restaurant67Mod 构造器中调用 {@code IntestineMod.register(modBus)}。
 * 本模块自包含：方块/物品 DeferredRegister、ChunkGenerator MapCodec、网络包、破坏伤害事件。
 */
public final class IntestineMod {

    private IntestineMod() {
    }

    /** 模组构造阶段调用：注册本模块全部内容与事件。 */
    public static void register(IEventBus modBus) {
        IntestineBlocks.BLOCKS.register(modBus);
        IntestineBlocks.ITEMS.register(modBus);
        // 自定义 ChunkGenerator MapCodec 注册进原版 CHUNK_GENERATOR 注册表
        modBus.addListener(IntestineMod::registerCodecs);
        modBus.addListener(IntestineNetwork::register);
        NeoForge.EVENT_BUS.register(IntestineEvents.class);
    }

    private static void registerCodecs(RegisterEvent event) {
        event.register(Registries.CHUNK_GENERATOR, helper ->
                helper.register(ResourceLocation.fromNamespaceAndPath(R67Constants.MOD_ID, "intestine"),
                        IntestineChunkGenerator.CODEC));
    }
}
