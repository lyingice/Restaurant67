package com.restaurant67.forge;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.effect.MobEffectInstance;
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
     * <p>两种来源的区别（按原作设定）：
     * <ul>
     *   <li><b>简易领域 / 弥须葛笼</b>：真正的「中和必中」，本方法直接返回 true（但简易领域有 integrity 衰减）；</li>
     *   <li><b>落花之情</b>：原作是「用咒力弹开所接触之物、把必中伤害削减到刮痧级」，<b>不是完全免疫</b>。
     *       因此这里改为按概率减免（{@link R67Config#fallingBlossomChance()}，默认 65%），
     *       且每次减免都会消耗自身持续时间，耗尽即失效。</li>
     * </ul>
     *
     * <p>调用方应在「进食失败置 failed」与「15 秒 forceKill」之前检查；
     * 中和为真时跳过该次失败/秒杀，并重置死期计时。
     */
    public static boolean isNeutralized(ServerLevel level, LivingEntity entity) {
        // 落花之情：按概率减免，不再是必免
        if (entity.hasEffect(R67Effects.FALLING_BLOSSOM.get())) {
            if (entity.getRandom().nextFloat() < R67Config.fallingBlossomChance()) {
                consumeFallingBlossom(entity);
                return true;
            }
            // 没挡下来：本次必中照常生效（原作里落花之情也只是"刮痧"，仍会吃伤害）
        }
        // 简易领域：实体位于任意活跃简易领域的有效圆内（真正的中和）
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

    /** 落花之情每次减免后消耗的持续时间（tick）：160 = 8 秒。 */
    private static final int BLOSSOM_COST_TICKS = 160;

    /** 减免成功时扣一段持续时间；扣光则效果直接消失，避免 60 秒内无限挡。 */
    private static void consumeFallingBlossom(LivingEntity entity) {
        MobEffectInstance inst = entity.getEffect(R67Effects.FALLING_BLOSSOM.get());
        if (inst == null) {
            return;
        }
        int left = inst.getDuration() - BLOSSOM_COST_TICKS;
        int amplifier = inst.getAmplifier();
        boolean ambient = inst.isAmbient();
        boolean visible = inst.isVisible();
        boolean showIcon = inst.showIcon();
        // MobEffectInstance.duration 是 private，只能移除后按剩余时长重新施加
        entity.removeEffect(R67Effects.FALLING_BLOSSOM.get());
        if (left > 0) {
            entity.addEffect(new MobEffectInstance(
                    R67Effects.FALLING_BLOSSOM.get(),
                    left, amplifier, ambient, visible, showIcon));
        }
    }
}
