package com.restaurant67.forge.sorcery;

import com.restaurant67.common.R67Constants;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Rarity;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

/**
 * 奇异法术模块自带注册（物品/实体）。不改动共享 R67Items/R67EntityTypes。
 * 声音复用共享 R67Sounds.DOMAIN_OPEN/DOMAIN_CLOSE（只调用，不编辑）。
 */
public final class SorceryRegistry {

    public static final DeferredRegister<Item> ITEMS =
            DeferredRegister.create(ForgeRegistries.ITEMS, R67Constants.MOD_ID);

    public static final DeferredRegister<EntityType<?>> ENTITY_TYPES =
            DeferredRegister.create(ForgeRegistries.ENTITY_TYPES, R67Constants.MOD_ID);

    /** 奇异法术：蹲下右键开 GUI，普通右键加速消化系统。 */
    public static final RegistryObject<Item> SORCERY_SPELL = ITEMS.register(
            "sorcery_spell",
            () -> new SorcerySpellItem(new Item.Properties().stacksTo(1).rarity(Rarity.EPIC)));

    /** 奇异传送门：存在 5 秒，触碰即传送，不存档。 */
    public static final RegistryObject<EntityType<SorceryPortalEntity>> SORCERY_PORTAL =
            ENTITY_TYPES.register("sorcery_portal",
                    () -> EntityType.Builder.<SorceryPortalEntity>of(SorceryPortalEntity::new, MobCategory.MISC)
                            .sized(1.9F, 2.0F)
                            .clientTrackingRange(8)
                            .updateInterval(20)
                            .noSave()
                            .fireImmune()
                            .build("sorcery_portal"));

    private SorceryRegistry() {
    }
}
