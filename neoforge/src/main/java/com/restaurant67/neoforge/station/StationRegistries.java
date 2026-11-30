package com.restaurant67.neoforge.station;

import com.restaurant67.common.R67Constants;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Rarity;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModLoadingContext;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * 饥饿站台模块自带注册（物品/实体 + 模块配置）。lead 集成时调用 {@link #register(IEventBus)}。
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

    /** 食物平台：3×3 食物格承载板，沿中央竖井逐层下降；可被踩上去站立，不存档，随站台重建。 */
    public static final DeferredHolder<EntityType<?>, EntityType<FoodPlatformEntity>> FOOD_PLATFORM = ENTITY_TYPES.register(
            "food_platform",
            () -> EntityType.Builder.<FoodPlatformEntity>of(FoodPlatformEntity::new, MobCategory.MISC)
                    .sized(6.0F, 0.25F)
                    .clientTrackingRange(8)
                    .updateInterval(20)
                    .noSave()
                    .fireImmune()
                    .build("food_platform"));

    /** 站台版黄金巨蟒：九格食物吃光后由空木碗变来，可吃（重负面状态）。 */
    public static final DeferredHolder<EntityType<?>, EntityType<StationGoldenPythonEntity>> STATION_GOLDEN_PYTHON =
            ENTITY_TYPES.register(
                    "station_golden_python",
                    () -> EntityType.Builder.<StationGoldenPythonEntity>of(
                                    StationGoldenPythonEntity::new, MobCategory.MISC)
                            .sized(1.1F, 0.75F)
                            .clientTrackingRange(8)
                            .updateInterval(20)
                            .noSave()
                            .fireImmune()
                            .build("station_golden_python"));

    /** 站台版草莓塔：与黄金巨蟒同批混出，吃了获得「草莓庇护」（短暂免疫饿死判定）。 */
    public static final DeferredHolder<EntityType<?>, EntityType<StationStrawberryTowerEntity>> STATION_STRAWBERRY_TOWER =
            ENTITY_TYPES.register(
                    "station_strawberry_tower",
                    () -> EntityType.Builder.<StationStrawberryTowerEntity>of(
                                    StationStrawberryTowerEntity::new, MobCategory.MISC)
                            .sized(0.9F, 0.9F)
                            .clientTrackingRange(8)
                            .updateInterval(20)
                            .noSave()
                            .fireImmune()
                            .build("station_strawberry_tower"));

    /** 站台版盘子：食物被取走后摆在该格上（几何取自 plate.bbmodel）。 */
    public static final DeferredHolder<EntityType<?>, EntityType<StationPlateEntity>> STATION_PLATE =
            ENTITY_TYPES.register(
                    "station_plate",
                    () -> EntityType.Builder.<StationPlateEntity>of(StationPlateEntity::new, MobCategory.MISC)
                            .sized(1.2F, 0.25F)
                            .clientTrackingRange(8)
                            .updateInterval(20)
                            .noSave()
                            .fireImmune()
                            .build("station_plate"));

    private StationRegistries() {
    }

    /** 模组构造阶段把本模块 DeferredRegister 接入 MOD 总线，并注册模块自带配置。 */
    public static void register(IEventBus modBus) {
        ITEMS.register(modBus);
        ENTITY_TYPES.register(modBus);
        StationEffects.EFFECTS.register(modBus);
        // 模块自带配置（不改 R67Config）：SERVER 类型与共享 COMMON 配置互不冲突
        // 显式命名，避免与 toilet 模块同为 SERVER 类型时抢占默认的 restaurant67-server.toml
        ModLoadingContext.get().getActiveContainer().registerConfig(ModConfig.Type.SERVER,
                StationConfig.SPEC, "restaurant67-station-server.toml");
    }
}
