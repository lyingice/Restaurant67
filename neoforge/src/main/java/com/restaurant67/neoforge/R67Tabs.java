package com.restaurant67.neoforge;

import com.restaurant67.common.R67Constants;
import com.restaurant67.neoforge.intestine.IntestineBlocks;
import com.restaurant67.neoforge.sorcery.SorceryRegistry;
import com.restaurant67.neoforge.station.StationRegistries;
import com.restaurant67.neoforge.toilet.ToiletItems;
import com.restaurant67.neoforge.tyrancy.TyrannyRegistry;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * 创造模式标签页注册。
 *
 * <p>所有本模组物品在此集中列出，作为创造栏的单一真源：
 * 各扩展模块（肠道/饥饿站台/扎啤石螺母/奇异法术/横行霸道）只注册物品，
 * 由本页签统一呈现，避免分散注入导致漏项或重复。
 */
public final class R67Tabs {

    public static final DeferredRegister<CreativeModeTab> TABS =
            DeferredRegister.create(Registries.CREATIVE_MODE_TAB, R67Constants.MOD_ID);

    public static final DeferredHolder<CreativeModeTab, CreativeModeTab> RESTAURANT67 = TABS.register("restaurant67",
            () -> CreativeModeTab.builder()
                    .title(Component.translatable("itemGroup.restaurant67"))
                    .icon(() -> new ItemStack(R67Items.BUSINESS_LICENSE_67.get()))
                    .displayItems((params, output) -> {
                        // 基础三件
                        output.accept(R67Items.BUSINESS_LICENSE_67.get());
                        output.accept(R67Items.SIMPLE_DOMAIN_TALISMAN.get());
                        output.accept(R67Items.FALLING_BLOSSOM_CHARM.get());
                        // 扩展模块（各自 DeferredRegister，此处延迟取值，注册完成后再执行）
                        output.accept(StationRegistries.STATION_TALISMAN.get());
                        output.accept(ToiletItems.DRAFT_STONE_NUT.get());
                        output.accept(SorceryRegistry.SORCERY_SPELL.get());
                        output.accept(TyrannyRegistry.TYRANNY_TALISMAN.get());
                        output.accept(IntestineBlocks.INTESTINE_BLOCK_ITEM.get());
                    })
                    .build());

    private R67Tabs() {
    }
}
