package com.restaurant67.neoforge.sorcery;

import com.restaurant67.neoforge.R67Chat;
import com.restaurant67.neoforge.R67Sounds;
import com.restaurant67.neoforge.SureHitNeutralizer;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;

/**
 * 加速消化系统（§E 必中术式）：喊话 + 反胃(nausea) + 饥饿(hunger)
 * + 腹泻累积/伤害 + 空腹免疫 + 领域内失 AI。
 *
 * <p>施加前必须通过 {@link SureHitNeutralizer} 判定；被中和则跳过本次必中。
 * 累计与状态机在 {@link SorceryDigestData}，这里只做「一次加速消化」的完整流程与文案。
 */
public final class SorceryCaster {

    /** 单次施法负面效果时长（tick）：200 = 10 秒。 */
    public static final int DIGEST_DURATION_TICKS = 200;
    /** 单次施法负面效果等级（1 = II 级）。 */
    public static final int DIGEST_AMPLIFIER = 1;
    /** 施法视野距离（格）。 */
    public static final double CAST_RANGE = 32.0D;

    private SorceryCaster() {
    }

    /** 对视野内目标施放加速消化系统（物品普通右键与 GUI 按钮共用）。 */
    public static void castDigest(ServerPlayer caster) {
        ServerLevel level = caster.serverLevel();
        LivingEntity target = SorceryTargeting.findTarget(caster, CAST_RANGE);
        if (target == null) {
            caster.displayClientMessage(
                    Component.translatable("message.restaurant67.sorcery.no_target"), true);
            return;
        }
        // 以使用者名义向本维度喊话
        R67Chat.sayAsPlayer(level, caster,
                Component.translatable("message.restaurant67.sorcery.shout").getString());
        // 联动：若目标体内有横行霸道进入者则逼出（intestine 模块）
        tryExpelIntruder(level, target);
        // 必中反制：简易领域/落花之情可中和本次必中
        if (SureHitNeutralizer.isNeutralized(level, target)) {
            caster.displayClientMessage(
                    Component.translatable("message.restaurant67.sorcery.neutralized"), true);
            return;
        }
        applyDigest(target, DIGEST_DURATION_TICKS, DIGEST_AMPLIFIER, caster, true);
        level.sendParticles(ParticleTypes.WITCH, target.getX(), target.getY() + 1.0D, target.getZ(),
                12, 0.3D, 0.5D, 0.3D, 0.02D);
        level.playSound(null, target.getX(), target.getY(), target.getZ(),
                R67Sounds.DOMAIN_OPEN.get(), SoundSource.PLAYERS, 0.5F, 1.8F);
    }

    /** 施加反胃 + 饥饿，并结算腹泻累积（无施法者上下文，供内部复用）。 */
    public static void applyDigest(LivingEntity target, int durationTicks, int amplifier) {
        applyDigest(target, durationTicks, amplifier, null, false);
    }

    /** 施加反胃 + 饥饿，并结算腹泻累积（带施法者反馈，不播累计进度）。 */
    public static void applyDigest(LivingEntity target, int durationTicks, int amplifier,
                                   ServerPlayer caster) {
        applyDigest(target, durationTicks, amplifier, caster, false);
    }

    /**
     * 施加反胃 + 饥饿，并结算腹泻累积（单次施法与领域必中脉冲共用）。
     *
     * @param caster    施法者，可为 null（领域脉冲时传领域持有者，用于反馈文案）
     * @param showStack 是否向施法者播报累计进度（领域每 5 秒脉冲时不播，避免刷屏）
     */
    public static void applyDigest(LivingEntity target, int durationTicks, int amplifier,
                                   ServerPlayer caster, boolean showStack) {
        target.addEffect(new MobEffectInstance(MobEffects.CONFUSION, durationTicks, amplifier));
        target.addEffect(new MobEffectInstance(MobEffects.HUNGER, durationTicks, amplifier));
        // 额外直接扣饥饿值：每次施加随机掉 1~4 点（生物没有饥饿值，只对玩家生效）
        if (target instanceof Player player) {
            net.minecraft.world.food.FoodData food = player.getFoodData();
            int drop = 1 + player.getRandom().nextInt(4);
            food.setFoodLevel(Math.max(0, food.getFoodLevel() - drop));
        }
        if (!(target.level() instanceof ServerLevel level)) {
            return;
        }
        SorceryDigestData.Result result = SorceryDigestData.get(level).noteDigest(level, target);
        report(caster, target, result, showStack);
    }

    /** 腹泻/空腹的提示文案：施法者看累计与结果，受害者看自身状态。 */
    private static void report(ServerPlayer caster, LivingEntity target,
                               SorceryDigestData.Result result, boolean showStack) {
        switch (result.kind()) {
            case ACCUMULATED -> {
                if (caster != null && showStack) {
                    caster.displayClientMessage(Component.translatable(
                            "message.restaurant67.sorcery.stack",
                            result.hits(), SorceryDigestData.DIARRHEA_THRESHOLD), true);
                }
            }
            case DIARRHEA -> {
                if (caster != null) {
                    caster.displayClientMessage(Component.translatable(
                            "message.restaurant67.sorcery.diarrhea_caster",
                            target.getDisplayName(), Math.round(result.damage())), false);
                    if (result.aiLost()) {
                        caster.displayClientMessage(Component.translatable(
                                "message.restaurant67.sorcery.ai_lost_caster",
                                target.getDisplayName()), true);
                    }
                }
                if (target instanceof ServerPlayer victim) {
                    victim.displayClientMessage(Component.translatable(
                            "message.restaurant67.sorcery.diarrhea_target"), false);
                    victim.displayClientMessage(Component.translatable(
                            "message.restaurant67.sorcery.fasting_start",
                            SorceryDigestData.FASTING_TICKS / 20), true);
                }
            }
            case FASTING -> {
                if (caster != null) {
                    caster.displayClientMessage(Component.translatable(
                            "message.restaurant67.sorcery.fasting_immune"), true);
                }
            }
            default -> {
            }
        }
    }


    /** 自用时饥饿加速时长（tick）：600 = 30 秒，足够把一层食物吃空一轮。 */
    private static final int SELF_HUNGER_TICKS = 600;
    /** 自用时饥饿等级（3 = IV 级）：饥饿值消耗很快，用来腾出进食空间。 */
    private static final int SELF_HUNGER_AMPLIFIER = 3;
    /** 自用时反胃时长（tick）：只做短暂的视觉反馈，不长时间干扰操作。 */
    private static final int SELF_CONFUSION_TICKS = 100;

    /**
     * 对自己施放加速消化系统（GUI 专用）。
     *
     * <p>与对他人施放的区别：核心目的是<b>加速自身饥饿值消耗</b>，让自己能连续吃下更多食物
     * （饥饿站台高层抢食、清空本层食物的用法）。因此给强饥饿效果、反胃仅作短暂反馈；
     * 仍然计入腹泻累积——自愿使用同样要承担「吃太猛会腹泻」的代价。
     */
    public static void castDigestSelf(ServerPlayer caster) {
        ServerLevel level = caster.serverLevel();
        R67Chat.sayAsPlayer(level, caster,
                Component.translatable("message.restaurant67.sorcery.shout_self").getString());
        caster.addEffect(new MobEffectInstance(MobEffects.CONFUSION,
                SELF_CONFUSION_TICKS, 0, false, true, true));
        caster.addEffect(new MobEffectInstance(MobEffects.HUNGER,
                SELF_HUNGER_TICKS, SELF_HUNGER_AMPLIFIER, false, true, true));
        caster.displayClientMessage(Component.translatable(
                "message.restaurant67.sorcery.digest_self", SELF_HUNGER_TICKS / 20), true);
        // 腹泻累积：自用同样计入，第 3 次仍会腹泻
        SorceryDigestData.Result result = SorceryDigestData.get(level).noteDigest(level, caster);
        report(caster, caster, result, true);
        level.sendParticles(ParticleTypes.WITCH, caster.getX(), caster.getY() + 1.0D, caster.getZ(),
                16, 0.35D, 0.6D, 0.35D, 0.02D);
        level.playSound(null, caster.getX(), caster.getY(), caster.getZ(),
                R67Sounds.DOMAIN_OPEN.get(), SoundSource.PLAYERS, 0.6F, 1.6F);
    }

    /**
     * 联动钩子：把宿主体内的横行霸道进入者逼出肠道。
     * intestine 模块就绪后为真实调用（{@code expelIntrudersOf}）。
     */
    private static boolean tryExpelIntruder(ServerLevel level, LivingEntity host) {
        return com.restaurant67.neoforge.intestine.IntestineManager.get(level).expelIntrudersOf(host) > 0;
    }
}