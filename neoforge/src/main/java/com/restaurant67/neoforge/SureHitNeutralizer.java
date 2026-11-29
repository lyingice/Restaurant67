package com.restaurant67.neoforge;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * 必中中和判定（#2）。
 *
 * <p>术式必中（进食失败判定、15 秒死期强秒杀）可被以下方式中和：
 * <ul>
 *   <li>实体处于任一活跃简易领域的有效圆内（#4）；</li>
 *   <li>实体持有「落花之情」效果（#5）。</li>
 * </ul>
 *
 * <p>预留 {@link Hook} 扩展点，后续领域展延等机制可直接注册，无需改动调用方。
 */
public final class SureHitNeutralizer {

    /** 扩展钩子：返回 true 表示该实体当前免疫必中。 */
    @FunctionalInterface
    public interface Hook {
        boolean isNeutralized(ServerLevel level, LivingEntity entity);
    }

    /** 已注册的扩展钩子；读多写少，使用写时复制列表保证遍历安全。 */
    private static final List<Hook> HOOKS = new CopyOnWriteArrayList<>();

    private SureHitNeutralizer() {
    }

    /** 注册扩展中和钩子（如领域展延）。 */
    public static void registerHook(Hook hook) {
        if (hook != null) {
            HOOKS.add(hook);
        }
    }

    /** 注销扩展中和钩子。 */
    public static void unregisterHook(Hook hook) {
        HOOKS.remove(hook);
    }

    /**
     * 实体当前是否处于必中中和状态。
     *
     * <p>调用方应在「进食失败置 failed」与「15 秒 forceKill」之前检查；
     * 中和为真时跳过该次失败/秒杀，并重置死期计时。
     */
    public static boolean isNeutralized(ServerLevel level, LivingEntity entity) {
        // 落花之情：持有即自动反击/抵消必中（1.21.1 效果判定使用 Holder）
        if (entity.hasEffect(R67Effects.FALLING_BLOSSOM)) {
            return true;
        }
        // 简易领域：实体位于任意活跃简易领域的有效圆内
        if (SimpleDomainManager.get(level).contains(
                entity.getX(), entity.getY(), entity.getZ())) {
            return true;
        }
        // 扩展钩子（领域展延等）
        for (Hook hook : HOOKS) {
            if (hook.isNeutralized(level, entity)) {
                return true;
            }
        }
        return false;
    }
}
