package com.restaurant67.forge.intestine;

import com.restaurant67.forge.SureHitNeutralizer;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;

import java.util.UUID;

/**
 * 肠道破坏伤害：肠道维度内方块被破坏 → 按区域反查宿主 → 对宿主造成伤害。
 *
 * <p>肠道内破坏<b>允许</b>（不注册 SealedRegions、不取消事件）——
 * 这正是「横行霸道」入侵者伤害宿主的核心手段。
 */
public final class IntestineEvents {

    /** 每破坏一格肠道方块对宿主造成的伤害（1 颗心）。 */
    private static final float BREAK_DAMAGE = 2.0F;

    private IntestineEvents() {
    }

    @SubscribeEvent
    public static void onBlockBreak(BlockEvent.BreakEvent event) {
        if (!(event.getLevel() instanceof ServerLevel level)) {
            return;
        }
        if (!level.dimension().equals(IntestineDimension.INTESTINE)) {
            return;
        }
        BlockPos pos = event.getPos();
        UUID hostId = IntestineManager.get(level).hostForBlock(level, pos);
        if (hostId == null) {
            return;
        }
        Player breaker = event.getPlayer();
        if (breaker != null && breaker.getUUID().equals(hostId)) {
            return; // 宿主自己拆自己的肠道不受伤
        }
        LivingEntity host = IntestineManager.resolveHost(level.getServer(), hostId);
        if (host == null || !host.isAlive()) {
            return;
        }
        // 破坏伤害属于「必中」反馈：先查中和（简易领域/落花之情可反制）
        if (host.level() instanceof ServerLevel hostLevel
                && SureHitNeutralizer.isNeutralized(hostLevel, host)) {
            return;
        }
        host.hurt(level.damageSources().generic(), BREAK_DAMAGE);
        if (host instanceof ServerPlayer hostPlayer) {
            hostPlayer.displayClientMessage(
                    Component.translatable("message.restaurant67.intestine.host_hurt"), true);
        }
    }
}
