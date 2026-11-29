package com.restaurant67.neoforge.client;

import com.restaurant67.neoforge.R67Blocks;
import com.restaurant67.neoforge.network.ModuleBarrierSyncPacket.Entry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * 客户端模块封闭球缓存：保存服务器同步的模块球，并计算结界覆层位置。
 *
 * <p>覆层位置 = 模块球内、实心且至少有一个空气邻格的方块。
 * 与主领域覆层相同，缓存随同步包重建；玩家移动或区块逐步加载时按节流懒重建。
 * 球消失/过期或断开连接后清空，覆层随之消失，原方块视觉恢复。
 */
public final class ClientModuleBarrierCache {

    /** 懒重建的最小间隔（tick），避免频繁扫描。 */
    private static final long REBUILD_INTERVAL = 20L;
    /** 玩家移动超过该距离后允许懒重建，补上新区块。 */
    private static final double MOVE_REBUILD_DISTANCE_SQR = 16.0D * 16.0D;

    private static List<Entry> barriers = List.of();
    private static final Set<BlockPos> EXPOSED = new HashSet<>();
    private static ResourceLocation builtDimension;
    private static long lastBuildTick = Long.MIN_VALUE;
    private static Vec3 lastBuildPos = Vec3.ZERO;

    private ClientModuleBarrierCache() {
    }

    /** 网络包到达：整体替换模块球列表并立即重建。 */
    public static void accept(List<Entry> entries) {
        barriers = List.copyOf(entries);
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null) {
            clearBuilt();
        } else {
            rebuild(level);
        }
    }

    /** 断开连接时清空，避免跨世界残留。 */
    public static void clear() {
        barriers = List.of();
        clearBuilt();
    }

    /** 当前可渲染的覆层方块坐标（只读）。 */
    public static Set<BlockPos> exposedPositions() {
        return Collections.unmodifiableSet(EXPOSED);
    }

    /**
     * 渲染前调用：维度切换时立即重建；玩家靠近模块球且移动/超时后懒重建，
     * 以补上后来加载的区块。全部球消失或过期时清空缓存。
     */
    public static void ensureFresh(ClientLevel level, Vec3 cameraPos) {
        long now = level.getGameTime();
        // 服务器未及时同步时，客户端按 endTick 兜底剔除过期球（0 = 不按时间失效）
        if (barriers.stream().anyMatch(entry -> isExpired(entry, now))) {
            barriers = barriers.stream().filter(entry -> !isExpired(entry, now)).toList();
            if (barriers.isEmpty()) {
                clearBuilt();
                return;
            }
        }
        if (!hasBarrierInCurrentDimension(level)) {
            clearBuilt();
            return;
        }

        boolean dimensionChanged = builtDimension == null
                || !builtDimension.equals(level.dimension().location());
        if (dimensionChanged) {
            rebuild(level);
            return;
        }

        boolean moved = lastBuildPos.distanceToSqr(cameraPos) > MOVE_REBUILD_DISTANCE_SQR;
        boolean intervalElapsed = now - lastBuildTick >= REBUILD_INTERVAL;
        if (intervalElapsed && (moved || isCameraNearBarrier(level, cameraPos, now))) {
            rebuild(level);
        }
    }

    /** 该球是否已到期；endTick=0 表示不按时间失效。 */
    private static boolean isExpired(Entry entry, long now) {
        return entry.endTick() > 0L && entry.endTick() <= now;
    }

    private static void clearBuilt() {
        EXPOSED.clear();
        builtDimension = null;
        lastBuildTick = Long.MIN_VALUE;
        lastBuildPos = Vec3.ZERO;
    }

    private static boolean hasBarrierInCurrentDimension(ClientLevel level) {
        String dimension = level.dimension().location().toString();
        long now = level.getGameTime();
        for (Entry entry : barriers) {
            if (entry.dimension().equals(dimension) && !isExpired(entry, now)) {
                return true;
            }
        }
        return false;
    }

    private static boolean isCameraNearBarrier(ClientLevel level, Vec3 cameraPos, long now) {
        String dimension = level.dimension().location().toString();
        for (Entry entry : barriers) {
            if (!entry.dimension().equals(dimension) || isExpired(entry, now)) {
                continue;
            }
            double dx = cameraPos.x - entry.cx();
            double dy = cameraPos.y - entry.cy();
            double dz = cameraPos.z - entry.cz();
            double reach = entry.radius() + 24.0D;
            if (dx * dx + dy * dy + dz * dz <= reach * reach) {
                return true;
            }
        }
        return false;
    }

    /**
     * 重建覆层缓存：遍历当前维度每个模块球包围盒，收集球内实心且有空气邻格的方块。
     * 结界方块本身已有实体视觉，跳过以免重复绘制。
     */
    private static void rebuild(ClientLevel level) {
        EXPOSED.clear();
        builtDimension = level.dimension().location();
        lastBuildTick = level.getGameTime();
        lastBuildPos = Minecraft.getInstance().player != null
                ? Minecraft.getInstance().player.position()
                : Vec3.ZERO;

        String dimension = builtDimension.toString();
        long now = level.getGameTime();
        int minBuildHeight = level.getMinBuildHeight();
        int maxBuildHeight = level.getMaxBuildHeight();

        for (Entry entry : barriers) {
            if (!entry.dimension().equals(dimension) || isExpired(entry, now)) {
                continue;
            }
            int minX = Mth.floor(entry.cx() - entry.radius());
            int maxX = Mth.floor(entry.cx() + entry.radius());
            int minY = Math.max(minBuildHeight, Mth.floor(entry.cy() - entry.radius()));
            int maxY = Math.min(maxBuildHeight - 1, Mth.floor(entry.cy() + entry.radius()));
            int minZ = Mth.floor(entry.cz() - entry.radius());
            int maxZ = Mth.floor(entry.cz() + entry.radius());
            double radiusSqr = entry.radius() * entry.radius();

            for (int x = minX; x <= maxX; x++) {
                double dx = x + 0.5D - entry.cx();
                for (int y = minY; y <= maxY; y++) {
                    double dy = y + 0.5D - entry.cy();
                    double dySqr = dy * dy;
                    for (int z = minZ; z <= maxZ; z++) {
                        double dz = z + 0.5D - entry.cz();
                        if (dx * dx + dySqr + dz * dz > radiusSqr) {
                            continue;
                        }
                        BlockPos pos = new BlockPos(x, y, z);
                        // 未加载区块不纳入缓存，后续懒重建会补上
                        if (!level.hasChunkAt(pos)) {
                            continue;
                        }
                        BlockState state = level.getBlockState(pos);
                        if (!state.isSolidRender(level, pos)) {
                            continue;
                        }
                        if (state.is(R67Blocks.DOMAIN_BARRIER_67.get())) {
                            continue;
                        }
                        if (hasAirNeighbor(level, pos)) {
                            EXPOSED.add(pos);
                        }
                    }
                }
            }
        }
    }

    private static boolean hasAirNeighbor(ClientLevel level, BlockPos pos) {
        for (Direction direction : Direction.values()) {
            BlockPos neighbor = pos.relative(direction);
            if (!level.hasChunkAt(neighbor)) {
                continue;
            }
            if (level.getBlockState(neighbor).isAir()) {
                return true;
            }
        }
        return false;
    }
}
