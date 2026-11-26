package com.restaurant67.neoforge;

import com.restaurant67.common.R67Constants;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;

/**
 * 「67食客」效果：减速 90%，作为通用控制的效果层。
 * MobEffect 构造器为 protected，故通过子类化创建。
 */
public class DinerMobEffect extends MobEffect {

    /** 固定的属性修饰符 ID，保证同一效果实例稳定。 */
    private static final ResourceLocation SPEED_MODIFIER =
            ResourceLocation.fromNamespaceAndPath(R67Constants.MOD_ID, "diner_speed");

    public DinerMobEffect() {
        super(MobEffectCategory.HARMFUL, 0xB22222);
        this.addAttributeModifier(Attributes.MOVEMENT_SPEED, SPEED_MODIFIER,
                -0.9D, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
    }
}
