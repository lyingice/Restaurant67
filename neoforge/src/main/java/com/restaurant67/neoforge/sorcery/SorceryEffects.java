package com.restaurant67.neoforge.sorcery;

import com.restaurant67.common.R67Constants;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * 奇异法术模块自带效果注册（不改动共享 R67Effects）。
 * 目前只有一个「空腹」标记效果，用于把腹泻后的免疫窗口显示在 HUD 上。
 * 1.21.1 的 MobEffectInstance 接受 Holder，故直接传 DeferredHolder。
 */
public final class SorceryEffects {

    public static final DeferredRegister<MobEffect> EFFECTS =
            DeferredRegister.create(Registries.MOB_EFFECT, R67Constants.MOD_ID);

    /** 空腹：腹泻后的免疫窗口（HUD 倒计时）。 */
    public static final DeferredHolder<MobEffect, MobEffect> FASTING =
            EFFECTS.register("sorcery_fasting", SorceryFastingEffect::new);

    /** 给目标挂上空腹效果（时长与 SavedData 的免疫窗口一致）。 */
    public static void applyFasting(LivingEntity target, int ticks) {
        target.addEffect(new MobEffectInstance(FASTING, ticks, 0, false, true, true));
    }

    public static boolean hasFasting(LivingEntity target) {
        return target.hasEffect(FASTING);
    }

    public static void removeFasting(LivingEntity target) {
        target.removeEffect(FASTING);
    }

    private SorceryEffects() {
    }
}
