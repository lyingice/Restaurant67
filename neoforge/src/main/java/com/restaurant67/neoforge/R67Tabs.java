package com.restaurant67.neoforge;

import com.restaurant67.common.R67Constants;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * 创造模式标签页注册。
 */
public final class R67Tabs {

    public static final DeferredRegister<CreativeModeTab> TABS =
            DeferredRegister.create(Registries.CREATIVE_MODE_TAB, R67Constants.MOD_ID);

    public static final DeferredHolder<CreativeModeTab, CreativeModeTab> RESTAURANT67 = TABS.register("restaurant67",
            () -> CreativeModeTab.builder()
                    .title(Component.translatable("itemGroup.restaurant67"))
                    .icon(() -> new ItemStack(R67Items.BUSINESS_LICENSE_67.get()))
                    .displayItems((params, output) -> {
                        output.accept(R67Items.BUSINESS_LICENSE_67.get());
                        output.accept(R67Items.SIMPLE_DOMAIN_TALISMAN.get());
                        output.accept(R67Items.FALLING_BLOSSOM_CHARM.get());
                    })
                    .build());

    private R67Tabs() {
    }
}
