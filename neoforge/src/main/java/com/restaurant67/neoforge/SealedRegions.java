package com.restaurant67.neoforge;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;

import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/**
 * 封闭区域聚合：各领域模块把封闭式结界球注册到这里，
 * DomainProtectionEvents 统一据此拦截挖掘/爆炸/活塞/传送（集成阶段接线）。
 *
 * <p>按 ServerLevel 身份聚合，key = ownerUUID + ":" + type；领域溃散时移除自己的球。
 */
public final class SealedRegions {

    private static final Map<ServerLevel, Map<String, Sphere>> BY_LEVEL =
            Collections.synchronizedMap(new IdentityHashMap<>());

    private SealedRegions() {
    }

    public static void addSphere(ServerLevel level, UUID owner, String type,
                                 double cx, double cy, double cz, double radius) {
        synchronized (BY_LEVEL) {
            BY_LEVEL.computeIfAbsent(level, k -> new LinkedHashMap<>())
                    .put(owner + ":" + type, new Sphere(cx, cy, cz, radius));
        }
    }

    public static void removeSphere(ServerLevel level, UUID owner, String type) {
        synchronized (BY_LEVEL) {
            Map<String, Sphere> spheres = BY_LEVEL.get(level);
            if (spheres != null) {
                spheres.remove(owner + ":" + type);
                if (spheres.isEmpty()) {
                    BY_LEVEL.remove(level);
                }
            }
        }
    }

    public static boolean hasAny(ServerLevel level) {
        synchronized (BY_LEVEL) {
            Map<String, Sphere> spheres = BY_LEVEL.get(level);
            return spheres != null && !spheres.isEmpty();
        }
    }

    public static boolean isSealed(ServerLevel level, BlockPos pos) {
        return contains(level, pos.getX() + 0.5D, pos.getY() + 0.5D, pos.getZ() + 0.5D);
    }

    public static boolean contains(ServerLevel level, double x, double y, double z) {
        synchronized (BY_LEVEL) {
            Map<String, Sphere> spheres = BY_LEVEL.get(level);
            if (spheres == null) {
                return false;
            }
            for (Sphere s : spheres.values()) {
                double dx = x - s.cx;
                double dy = y - s.cy;
                double dz = z - s.cz;
                if (dx * dx + dy * dy + dz * dz <= s.radius * s.radius) {
                    return true;
                }
            }
            return false;
        }
    }

    private static final class Sphere {
        private final double cx;
        private final double cy;
        private final double cz;
        private final double radius;

        private Sphere(double cx, double cy, double cz, double radius) {
            this.cx = cx;
            this.cy = cy;
            this.cz = cz;
            this.radius = radius;
        }
    }
}
