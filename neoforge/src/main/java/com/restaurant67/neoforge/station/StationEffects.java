package com.restaurant67.neoforge.station;

import com.restaurant67.common.R67Constants;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * 饥饿站台模块自带状态效果注册（NeoForge）。
 *
 * <p>草莓庇护：吃掉草莓塔后获得，期间站台的饿死判定被跳过。
 */
public final class StationEffects {

    public static final DeferredRegister<MobEffect> EFFECTS =
            DeferredRegister.create(Registries.MOB_EFFECT, R67Constants.MOD_ID);

    public static final DeferredHolder<MobEffect, MobEffect> STRAWBERRY_GRACE =
            EFFECTS.register("strawberry_grace", StrawberryGraceEffect::new);

    private StationEffects() {
    }

    private static final class StrawberryGraceEffect extends MobEffect {
        private StrawberryGraceEffect() {
            super(MobEffectCategory.BENEFICIAL, 0xC0392B);
        }
    }
}
