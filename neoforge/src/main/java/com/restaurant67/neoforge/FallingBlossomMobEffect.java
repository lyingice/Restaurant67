package com.restaurant67.neoforge;

import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;

/**
 * 「落花之情」效果（#5）：持有期间自动反击/抵消术式必中。
 * MobEffect 构造器在部分版本为 protected，故统一通过子类化创建。
 */
public class FallingBlossomMobEffect extends MobEffect {

    public FallingBlossomMobEffect() {
        super(MobEffectCategory.BENEFICIAL, 0xFFB7C5);
    }
}
