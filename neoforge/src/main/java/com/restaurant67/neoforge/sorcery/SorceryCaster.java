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

/**
 * 加速消化系统（§E 必中术式）：喊话 + 反胃(nausea) + 饥饿(hunger)。
 * 施加前必须通过 {@link SureHitNeutralizer} 判定；被中和则跳过本次必中。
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
        // 联动：若目标体内有横行霸道进入者则逼出（TODO 占位，lead 接线）
        tryExpelIntruder(level, target);
        // 必中反制：简易领域/落花之情可中和本次必中
        if (SureHitNeutralizer.isNeutralized(level, target)) {
            caster.displayClientMessage(
                    Component.translatable("message.restaurant67.sorcery.neutralized"), true);
            return;
        }
        applyDigest(target, DIGEST_DURATION_TICKS, DIGEST_AMPLIFIER);
        level.sendParticles(ParticleTypes.WITCH, target.getX(), target.getY() + 1.0D, target.getZ(),
                12, 0.3D, 0.5D, 0.3D, 0.02D);
        level.playSound(null, target.getX(), target.getY(), target.getZ(),
                R67Sounds.DOMAIN_OPEN.get(), SoundSource.PLAYERS, 0.5F, 1.8F);
    }

    /** 施加反胃 + 饥饿（单次施法与领域必中脉冲共用）。1.21.1 的 MobEffects 常量为 Holder。 */
    public static void applyDigest(LivingEntity target, int durationTicks, int amplifier) {
        target.addEffect(new MobEffectInstance(MobEffects.CONFUSION, durationTicks, amplifier));
        target.addEffect(new MobEffectInstance(MobEffects.HUNGER, durationTicks, amplifier));
    }

    /**
     * 联动钩子：把宿主体内的横行霸道进入者逼出肠道。
     *
     * <p>TODO(lead 接线)：intestine 模块就绪后替换为真实调用，例如：
     * <pre>
     *   IntestineManager mgr = IntestineManager.get(level);
     *   for (ServerPlayer intruder : mgr.intrudersOf(host)) {
     *       mgr.forceExpel(intruder);
     *   }
     * </pre>
     * 当前为本地占位（返回 false = 未逼出任何进入者），不 import 尚不存在的
     * IntestineManager，保证本模块独立编译。
     */
    private static boolean tryExpelIntruder(ServerLevel level, LivingEntity host) {
        return com.restaurant67.neoforge.intestine.IntestineManager.get(level).expelIntrudersOf(host) > 0;
    }
}
