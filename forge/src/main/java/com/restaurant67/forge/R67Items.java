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

    /** 简易领域符（#4）：右键激活玩家的简易领域。 */
    public static final RegistryObject<Item> SIMPLE_DOMAIN_TALISMAN = ITEMS.register(
            "simple_domain_talisman",
            () -> new SimpleDomainTalismanItem(new Item.Properties()
                    .stacksTo(1)
                    .rarity(Rarity.RARE)));

    /** 落花之情符（#5）：右键授予自身落花之情效果。 */
    public static final RegistryObject<Item> FALLING_BLOSSOM_CHARM = ITEMS.register(
            "falling_blossom_charm",
            () -> new FallingBlossomCharmItem(new Item.Properties()
                    .stacksTo(16)
                    .rarity(Rarity.UNCOMMON)));

    private R67Items() {
    }
}
