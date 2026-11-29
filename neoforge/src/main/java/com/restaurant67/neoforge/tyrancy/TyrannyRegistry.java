package com.restaurant67.neoforge.tyrancy;

import com.restaurant67.common.R67Constants;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Rarity;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * 横行霸道模块自带注册（物品）。不改动共享 R67Items/R67Tabs。
 * 声音复用共享 R67Sounds.DOMAIN_OPEN/DOMAIN_CLOSE（只调用，不编辑）。
 */
public final class TyrannyRegistry {

    public static final DeferredRegister<Item> ITEMS =
            DeferredRegister.create(Registries.ITEM, R67Constants.MOD_ID);

    /** 横行霸道领域展开道具：不可堆叠，常驻附魔光效。 */
    public static final DeferredHolder<Item, Item> TYRANNY_TALISMAN = ITEMS.register(
            "tyranny_talisman",
            () -> new TyrannyTalismanItem(new Item.Properties().stacksTo(1).rarity(Rarity.EPIC)));

    private TyrannyRegistry() {
    }
}
