package com.restaurant67.neoforge.toilet;

import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.Level;

/**
 * 黄金巨蟒（其实是大便）：搞笑造型盘绕实体，无攻击、无 AI 目标，安静地待在领域里。
 * 模型/贴图为占位（金棕色盘绕状），造型后续美化。
 */
public class GoldenPythonEntity extends Mob {

    public GoldenPythonEntity(EntityType<? extends Mob> type, Level level) {
        super(type, level);
    }

    /** 不注册任何 AI 目标：无攻击、无游荡，就是一坨安静的「巨蟒」。 */
    @Override
    protected void registerGoals() {
    }

    /** 不因距离 despawn（生命周期由领域管理器负责）。 */
    @Override
    public boolean removeWhenFarAway(double distance) {
        return false;
    }
}
