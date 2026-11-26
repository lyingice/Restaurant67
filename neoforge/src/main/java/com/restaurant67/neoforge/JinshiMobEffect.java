package com.restaurant67.neoforge;

import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;

/**
 * 「进石」效果：进食成功的等级标记，中性金色，无属性修饰。
 * MobEffect 构造器在部分版本为 protected，故统一通过子类化创建。
 */
public class JinshiMobEffect extends MobEffect {

    public JinshiMobEffect() {
        super(MobEffectCategory.NEUTRAL, 0xD4AF37);
    }
}
