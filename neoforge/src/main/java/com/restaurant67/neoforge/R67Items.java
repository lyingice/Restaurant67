package com.restaurant67.neoforge;

import com.restaurant67.common.R67Constants;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Rarity;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * 物品注册。
 */
public final class R67Items {

    public static final DeferredRegister.Items ITEMS =
            DeferredRegister.createItems(R67Constants.MOD_ID);

    public static final DeferredHolder<Item, BusinessLicenseItem> BUSINESS_LICENSE_67 = ITEMS.register(
            "business_license_67",
            () -> new BusinessLicenseItem(new Item.Properties()
                    .stacksTo(1)
                    .rarity(Rarity.UNCOMMON)));

    private R67Items() {
    }
}
