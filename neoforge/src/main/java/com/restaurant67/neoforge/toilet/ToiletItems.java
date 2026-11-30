package com.restaurant67.neoforge.toilet;

import com.restaurant67.common.R67Constants;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Rarity;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.DeferredHolder;

/**
 * toilet 模块自有物品注册（不改 R67Items）。
 *
 * <p>物品 id 仍为 draft_stone_nut：改 id 会让旧存档里的手套变成空气，因此只改显示名与造型。
 */
public final class ToiletItems {

    public static final DeferredRegister.Items ITEMS =
            DeferredRegister.createItems(R67Constants.MOD_ID);

    /** 无限手套：右键展开封闭式领域 / 已有领域时立即打响指；蹲下右键展开开放式领域。 */
    public static final DeferredHolder<Item, Item> DRAFT_STONE_NUT = ITEMS.register(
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
