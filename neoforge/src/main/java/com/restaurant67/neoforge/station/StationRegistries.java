package com.restaurant67.neoforge.station;

import com.restaurant67.common.R67Constants;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Rarity;
import net.neoforged.bus.api.IEventBus;
import net.minecraft.core.registries.Registries;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * 饥饿站台模块自带注册（物品/实体）。lead 集成时调用 {@link #register(IEventBus)}。
 * 不修改任何共享注册类。
 */
public final class StationRegistries {

    public static final DeferredRegister.Items ITEMS =
            DeferredRegister.createItems(R67Constants.MOD_ID);

    public static final DeferredRegister<EntityType<?>> ENTITY_TYPES =
            DeferredRegister.create(Registries.ENTITY_TYPE, R67Constants.MOD_ID);

    /** 饥饿站台领域展开道具。 */
    public static final DeferredHolder<Item, StationTalismanItem> STATION_TALISMAN = ITEMS.register(
            "station_talisman",
            () -> new StationTalismanItem(new Item.Properties().stacksTo(1).rarity(Rarity.RARE)));

    /** 食物平台：承载食物沿中央竖井逐层下降，不存档，随站台重建。 */
    public static final DeferredHolder<EntityType<?>, EntityType<FoodPlatformEntity>> FOOD_PLATFORM = ENTITY_TYPES.register(
            "food_platform",
            () -> EntityType.Builder.<FoodPlatformEntity>of(FoodPlatformEntity::new, MobCategory.MISC)
                    .sized(2.0F, 0.25F)
                    .clientTrackingRange(8)
                    .updateInterval(20)
                    .noSave()
                    .fireImmune()
                    .build("food_platform"));

    private StationRegistries() {
    }

    /** 模组构造阶段把本模块 DeferredRegister 接入 MOD 总线。 */
    public static void register(IEventBus modBus) {
        ITEMS.register(modBus);
        ENTITY_TYPES.register(modBus);
    }
}
