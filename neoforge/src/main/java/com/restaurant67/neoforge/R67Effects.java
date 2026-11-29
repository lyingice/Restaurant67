package com.restaurant67.neoforge;

import com.restaurant67.common.R67Constants;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.effect.MobEffect;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * 效果注册。
 */
public final class R67Effects {

    public static final DeferredRegister<MobEffect> EFFECTS =
            DeferredRegister.create(Registries.MOB_EFFECT, R67Constants.MOD_ID);

    public static final DeferredHolder<MobEffect, DinerMobEffect> DINER_67 =
            EFFECTS.register("diner_67", DinerMobEffect::new);

    /** 进石：进食成功的等级标记。 */
    public static final DeferredHolder<MobEffect, JinshiMobEffect> JINSHI_67 =
            EFFECTS.register("jinshi_67", JinshiMobEffect::new);

    /** 落花之情（#5）：持有期间自动抵消术式必中。 */
    public static final DeferredHolder<MobEffect, FallingBlossomMobEffect> FALLING_BLOSSOM =
            EFFECTS.register("falling_blossom", FallingBlossomMobEffect::new);

    private R67Effects() {
    }
}
