package com.restaurant67.neoforge;

import com.restaurant67.common.R67Constants;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * 实体类型注册。
 */
public final class R67EntityTypes {

    public static final DeferredRegister<EntityType<?>> ENTITY_TYPES =
            DeferredRegister.create(Registries.ENTITY_TYPE, R67Constants.MOD_ID);

    /** 67餐桌：纯展示实体，不存档，随领域重建。 */
    public static final DeferredHolder<EntityType<?>, EntityType<Table67Entity>> TABLE_67 =
            ENTITY_TYPES.register(
                    "table_67",
                    () -> EntityType.Builder.<Table67Entity>of(Table67Entity::new, MobCategory.MISC)
                            .sized(1.0F, 1.0F)
                            .clientTrackingRange(8)
                            .updateInterval(20)
                            .noSave()
                            .fireImmune()
                            .build("table_67"));

    private R67EntityTypes() {
    }
}
