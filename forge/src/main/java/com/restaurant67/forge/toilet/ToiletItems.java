package com.restaurant67.forge.toilet;

import com.restaurant67.common.R67Constants;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Rarity;
import net.minecraftforge.event.BuildCreativeModeTabContentsEvent;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

/**
 * toilet 模块自有物品注册（不改 R67Items）。
 */
public final class ToiletItems {

    public static final DeferredRegister<Item> ITEMS =
            DeferredRegister.create(ForgeRegistries.ITEMS, R67Constants.MOD_ID);

    /** 扎啤石螺母领域展开道具：右键封闭展开，蹲下右键开放展开。 */
    public static final RegistryObject<Item> DRAFT_STONE_NUT = ITEMS.register(
            "draft_stone_nut",
            () -> new DraftStoneNutItem(new Item.Properties()
                    .stacksTo(1)
                    .rarity(Rarity.EPIC)));

    /** 注入原版战斗创造栏（不改 R67Tabs）。 */
    public static void onBuildCreativeTab(BuildCreativeModeTabContentsEvent event) {
        if (event.getTabKey() == CreativeModeTabs.COMBAT) {
            event.accept(DRAFT_STONE_NUT.get());
        }
    }

    private ToiletItems() {
    }
}
