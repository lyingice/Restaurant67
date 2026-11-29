package com.restaurant67.neoforge.toilet;

import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.Level;

/**
 * 围观群众：无攻击能力的看热闹实体。
 * 不注册攻击/游荡目标，只由 ToiletDomainManager 驱动头部注视被命中者。
 * 数量达到 5 时触发被命中者的「羞愧三分支」。模型/贴图为占位，造型后续美化。
 */
public class SpectatorMobEntity extends Mob {

    public SpectatorMobEntity(EntityType<? extends Mob> type, Level level) {
        super(type, level);
    }

    /** 不注册任何 AI 目标：无攻击，纯围观。 */
    @Override
    protected void registerGoals() {
    }

    @Override
    public boolean removeWhenFarAway(double distance) {
        return false;
    }
}
