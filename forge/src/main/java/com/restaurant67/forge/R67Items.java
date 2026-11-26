package com.restaurant67.forge;

import com.restaurant67.common.R67Constants;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Rarity;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

/**
 * 物品注册。
 */
public final class R67Items {

    public static final DeferredRegister<Item> ITEMS =
            DeferredRegister.create(ForgeRegistries.ITEMS, R67Constants.MOD_ID);

    public static final RegistryObject<Item> BUSINESS_LICENSE_67 = ITEMS.register(
            "business_license_67",
            () -> new BusinessLicenseItem(new Item.Properties()
                    .stacksTo(1)
                    .rarity(Rarity.UNCOMMON)));

    private R67Items() {
    }
}
