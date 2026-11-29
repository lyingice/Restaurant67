package com.restaurant67.neoforge.toilet;

import com.restaurant67.common.R67Constants;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.minecraft.core.registries.Registries;
import net.neoforged.neoforge.registries.DeferredHolder;

/**
 * toilet 模块自有实体注册（不改 R67EntityTypes）。
 * 三种实体均 noSave：生命周期完全由 ToiletDomainManager 管理，读档后按持久化计数重建。
 */
public final class ToiletEntityTypes {

    public static final DeferredRegister<EntityType<?>> ENTITY_TYPES =
            DeferredRegister.create(Registries.ENTITY_TYPE, R67Constants.MOD_ID);

    /** 公厕：被命中者的硬控坐骑，无物理、不存档。 */
    public static final DeferredHolder<EntityType<?>, EntityType<PublicToiletEntity>> PUBLIC_TOILET = ENTITY_TYPES.register(
            "public_toilet",
            () -> EntityType.Builder.<PublicToiletEntity>of(PublicToiletEntity::new, MobCategory.MISC)
                    .sized(0.9F, 1.0F)
                    .clientTrackingRange(8)
                    .updateInterval(20)
                    .noSave()
                    .fireImmune()
                    .build("public_toilet"));

    /** 黄金巨蟒（其实是大便）：搞笑造型，无攻击。 */
    public static final DeferredHolder<EntityType<?>, EntityType<GoldenPythonEntity>> GOLDEN_PYTHON = ENTITY_TYPES.register(
            "golden_python",
            () -> EntityType.Builder.<GoldenPythonEntity>of(GoldenPythonEntity::new, MobCategory.CREATURE)
                    .sized(1.2F, 0.85F)
                    .clientTrackingRange(8)
                    .updateInterval(3)
                    .noSave()
                    .build("golden_python"));

    /** 围观群众：无攻击能力，只会盯着被命中者看。 */
    public static final DeferredHolder<EntityType<?>, EntityType<SpectatorMobEntity>> SPECTATOR_MOB = ENTITY_TYPES.register(
            "spectator_mob",
            () -> EntityType.Builder.<SpectatorMobEntity>of(SpectatorMobEntity::new, MobCategory.MISC)
                    .sized(0.6F, 1.9F)
                    .clientTrackingRange(8)
                    .updateInterval(3)
                    .noSave()
                    .build("spectator_mob"));

    /** MOD 总线：为两种 Mob 注册基础属性。 */
    public static void onAttributeCreate(EntityAttributeCreationEvent event) {
        event.put(GOLDEN_PYTHON.get(), Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, 20.0D)
                .add(Attributes.MOVEMENT_SPEED, 0.15D)
                .add(Attributes.KNOCKBACK_RESISTANCE, 1.0D)
                .build());
        event.put(SPECTATOR_MOB.get(), Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, 10.0D)
                .add(Attributes.MOVEMENT_SPEED, 0.25D)
                .build());
    }

    private ToiletEntityTypes() {
    }
}
