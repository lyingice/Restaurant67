package com.restaurant67.neoforge;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;

import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * 封闭区域聚合：各领域模块把封闭式结界球注册到这里，
 * DomainProtectionEvents 统一据此拦截挖掘/爆炸/活塞/传送（集成阶段接线）。
 *
 * <p>按 ServerLevel 身份聚合，key = ownerUUID + ":" + type；领域溃散时移除自己的球。
 * 球可携带起止 gameTime，供 ModuleBarrierShells 驱动模块结界壳的渐建与崩溃。
 */
public final class SealedRegions {

    private static final Map<ServerLevel, Map<String, Sphere>> BY_LEVEL =
            Collections.synchronizedMap(new IdentityHashMap<>());

    private SealedRegions() {
    }

    /** 旧重载：不携带时间信息，壳按立即可见处理（end=0 表示不按时间崩溃）。 */
    public static void addSphere(ServerLevel level, UUID owner, String type,
                                 double cx, double cy, double cz, double radius) {
        addSphere(level, owner, type, cx, cy, cz, radius, 0L, 0L);
    }

    /**
     * 注册带起止时间的封闭球。
     *
     * @param startTick 开始渐建的 gameTime；0 表示无渐建起点
     * @param endTick   预计溃散的 gameTime；0 表示不按时间自动崩溃
     */
    public static void addSphere(ServerLevel level, UUID owner, String type,
                                 double cx, double cy, double cz, double radius,
                                 long startTick, long endTick) {
        synchronized (BY_LEVEL) {
            BY_LEVEL.computeIfAbsent(level, k -> new LinkedHashMap<>())
                    .put(owner + ":" + type,
                            new Sphere(owner, type, cx, cy, cz, radius, startTick, endTick));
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

    /**
     * 返回该维度全部封闭球的线程安全快照拷贝。
     * 供 ModuleBarrierShells 在 tick 中遍历，避免持锁期间被模块增删球影响。
     */
    public static List<SphereView> snapshot(ServerLevel level) {
        synchronized (BY_LEVEL) {
            Map<String, Sphere> spheres = BY_LEVEL.get(level);
            if (spheres == null || spheres.isEmpty()) {
                return List.of();
            }
            List<SphereView> views = new ArrayList<>(spheres.size());
            for (Map.Entry<String, Sphere> entry : spheres.entrySet()) {
                Sphere s = entry.getValue();
                views.add(new SphereView(entry.getKey(), s.owner, s.type,
                        s.cx, s.cy, s.cz, s.radius, s.startTick, s.endTick));
            }
            // List.copyOf 生成不可变副本，调用方无需再同步
            return List.copyOf(views);
        }
    }

    /** 球的只读快照视图。 */
    public record SphereView(String key, UUID owner, String type,
                             double cx, double cy, double cz, double radius,
                             long startTick, long endTick) {
    }

    private static final class Sphere {
        private final UUID owner;
        private final String type;
        private final double cx;
        private final double cy;
        private final double cz;
        private final double radius;
        private final long startTick;
        private final long endTick;

        private Sphere(UUID owner, String type, double cx, double cy, double cz,
                       double radius, long startTick, long endTick) {
            this.owner = owner;
            this.type = type;
            this.cx = cx;
            this.cy = cy;
            this.cz = cz;
            this.radius = radius;
            this.startTick = startTick;
            this.endTick = endTick;
        }
    }
}
