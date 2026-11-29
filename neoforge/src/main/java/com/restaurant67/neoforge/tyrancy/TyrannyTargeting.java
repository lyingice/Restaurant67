package com.restaurant67.neoforge.tyrancy;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

import java.util.Optional;
import java.util.function.Predicate;

/**
 * 视野目标选取（参考 sorcery/SorceryTargeting）：先对方块做射线裁剪，
 * 再在视线范围内扫描实体包围盒，取最近且不被方块遮挡的生物。
 */
public final class TyrannyTargeting {

    private TyrannyTargeting() {
    }

    /** 返回视野内最近的生物目标；无目标返回 null。 */
    public static LivingEntity findTarget(ServerPlayer player, double range) {
        return findTarget(player, range, entity -> true);
    }

    /**
     * 选取「横行霸道·蚁人化」宿主：先视线拾取非玩家生物；
     * 失败则取范围内最近的非玩家生物（不包含玩家与旁观者）。
     */
    public static LivingEntity findHost(ServerPlayer player, double range) {
        LivingEntity seen = findTarget(player, range, entity -> !(entity instanceof Player));
        return seen != null ? seen : findNearestNonPlayer(player, range);
    }

    private static LivingEntity findTarget(ServerPlayer player, double range, Predicate<Entity> filter) {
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
                e -> e instanceof LivingEntity && e.isAlive() && !e.isSpectator() && filter.test(e))) {
            AABB box = entity.getBoundingBox().inflate(entity.getPickRadius());
            double dist;
            if (box.contains(eye)) {
                dist = 0.0D;
            } else {
                Optional<Vec3> hit = box.clip(eye, end);
                if (hit.isEmpty()) {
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

    /** 获取范围内最近的非玩家活体（按实际距离判定，最多 range 格）。 */
    private static LivingEntity findNearestNonPlayer(ServerPlayer player, double range) {
        ServerLevel level = player.serverLevel();
        double rangeSqr = range * range;
        LivingEntity best = null;
        double bestSqr = rangeSqr;
        for (LivingEntity entity : level.getEntitiesOfClass(LivingEntity.class,
                player.getBoundingBox().inflate(range),
                e -> e != player && !(e instanceof Player) && e.isAlive() && !e.isSpectator())) {
            double distanceSqr = player.distanceToSqr(entity);
            if (distanceSqr <= bestSqr) {
                bestSqr = distanceSqr;
                best = entity;
            }
        }
        return best;
    }
}
