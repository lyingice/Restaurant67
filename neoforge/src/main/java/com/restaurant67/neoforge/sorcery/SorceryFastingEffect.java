package com.restaurant67.neoforge.sorcery;

import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;

/**
 * 「空腹」效果（腹泻之后的状态标记）。
 *
 * <p>免疫逻辑不写在效果里：真实的免疫窗口与失 AI 状态由
 * {@link SorceryDigestData}（SavedData）持久化驱动，本效果只负责
 * 让玩家在 HUD / 物品栏看到剩余倒计时，并让状态跟随实体存档。
 * 构造器在部分版本为 protected，故统一通过子类化创建。
 */
public class SorceryFastingEffect extends MobEffect {

    public SorceryFastingEffect() {
        super(MobEffectCategory.HARMFUL, 0x9E7A3F);
    }
}
