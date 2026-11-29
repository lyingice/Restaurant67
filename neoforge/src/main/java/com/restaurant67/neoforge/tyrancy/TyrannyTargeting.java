package com.restaurant67.neoforge.tyrancy;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

import java.util.Optional;

/**
 * 视野目标选取（参考 sorcery/SorceryTargeting）：先对方块做射线裁剪，
 * 再在视线范围内扫描实体包围盒，取最近且不被方块遮挡的生物。
 * 因跳过缩小机制，所有非自身活体均可作目标（getEntities 已排除自身）。
 */
public final class TyrannyTargeting {

    private TyrannyTargeting() {
    }

    /** 返回视野内最近的生物目标；无目标返回 null。 */
    public static LivingEntity findTarget(ServerPlayer player, double range) {
        ServerLevel level = player.serverLevel();
        Vec3 eye = player.getEyePosition();
        Vec3 look = player.getViewVector(1.0F);
        Vec3 end = eye.add(look.scale(range));
        // 方块遮挡：射线打到方块时，目标必须位于方块之前
        BlockHitResult blockHit = level.clip(new ClipContext(
                eye, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
        double maxDist = eye.distanceTo(blockHit.getLocation());
        AABB searchBox = player.getBoundingBox().expandTowards(look.scale(range)).inflate(1.0D);
        LivingEntity best = null;
        double bestDist = maxDist;
        for (Entity entity : level.getEntities(player, searchBox,
                e -> e instanceof LivingEntity && e.isAlive() && !e.isSpectator())) {
            AABB box = entity.getBoundingBox().inflate(entity.getPickRadius());
            double dist;
            if (box.contains(eye)) {
                dist = 0.0D;
            } else {
                Optional<Vec3> hit = box.clip(eye, end);
                if (!hit.isPresent()) {
                    continue;
                }
                dist = eye.distanceTo(hit.get());
            }
            if (dist < bestDist) {
                bestDist = dist;
                best = (LivingEntity) entity;
            }
        }
        return best;
    }
}
