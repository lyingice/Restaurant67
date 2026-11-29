package com.restaurant67.forge;

import com.restaurant67.common.R67Constants;
import com.restaurant67.forge.network.R67Network;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.server.ServerStoppingEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * 模块封闭结界壳统一接入。
 *
 * <p>tyranny/sorcery/station/toilet 只把封闭球登记到 {@link SealedRegions}，
 * 本身没有方块壳视觉。本类在服务端 tick 末尾按快照统一维护：
 * <ul>
 *   <li>新球 → 收集球壳可替换坐标，40 tick 内渐建 {@link R67Blocks#DOMAIN_BARRIER_67}；</li>
 *   <li>到期前最后 100 tick → 从已放置列表尾部按剩余比例清除；</li>
 *   <li>球从快照消失 → 清空该壳全部方块，set air 幂等。</li>
 * </ul>
 *
 * <p>主 DomainManager 拥有自己的持久化壳且不注册 SealedRegions，
 * 因此这里不会与主模块重复建壳。创造模式破坏的壳块不重建；
 * 壳方块归属查询供 DomainProtectionEvents 识别并放行创造破坏。
 */
@Mod.EventBusSubscriber(modid = R67Constants.MOD_ID,
        bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class ModuleBarrierShells {

    /** 渐建窗口（tick）：与主模块一致，40t 长满球壳。 */
    private static final long BUILD_WINDOW = 40L;
    /** 崩溃窗口（tick）：仅在领域最后 100t 迅速崩溃。 */
    private static final long COLLAPSE_WINDOW = 100L;
    /** 结界壳厚度：距离 ∈ [r-0.7, r+0.3]（与主模块一致）。 */
    private static final double INNER_OFFSET = 0.7D;
    private static final double OUTER_OFFSET = 0.3D;
    /** 模块球同步周期（tick）：球集合无变化时每 20t 兜底重发。 */
    private static final long SYNC_INTERVAL = 20L;

    /** 维度 → (球 key → 壳状态)；仅服务端线程访问，仍做同步以兼容事件查询。 */
    private static final Map<ServerLevel, Map<String, Shell>> SHELLS =
            Collections.synchronizedMap(new IdentityHashMap<>());
    /** 维度 → 上次下发的球集合签名；用于“变化即发”。 */
    private static final Map<ServerLevel, String> LAST_SYNC_SIGNATURE =
            Collections.synchronizedMap(new IdentityHashMap<>());
    /** 维度 → 上次下发 gameTime。 */
    private static final Map<ServerLevel, Long> LAST_SYNC_TICK =
            Collections.synchronizedMap(new IdentityHashMap<>());

    private ModuleBarrierShells() {
    }

    /** 服务端 tick 末尾统一驱动全部维度的模块壳。 */
    @SubscribeEvent
    public static void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        MinecraftServer server = event.getServer();
        if (!server.isRunning()) {
            return;
        }
        for (ServerLevel level : server.getAllLevels()) {
            tickLevel(level);
        }
    }

    /** 服务器正常关闭时清空全部模块壳，避免壳方块遗留在存档中。 */
    @SubscribeEvent
    public static void onServerStopping(ServerStoppingEvent event) {
        synchronized (SHELLS) {
            for (Map.Entry<ServerLevel, Map<String, Shell>> entry : SHELLS.entrySet()) {
                for (Shell shell : entry.getValue().values()) {
                    clearShell(entry.getKey(), shell);
                }
            }
            SHELLS.clear();
            LAST_SYNC_SIGNATURE.clear();
            LAST_SYNC_TICK.clear();
        }
    }

    /** 单维度一步：同步快照、建立新壳、推进渐建/崩溃、清理消失球。 */
    private static void tickLevel(ServerLevel level) {
        List<SealedRegions.SphereView> snapshot = SealedRegions.snapshot(level);
        long now = level.getGameTime();
        synchronized (SHELLS) {
            Map<String, Shell> shells = SHELLS.computeIfAbsent(level, k -> new LinkedHashMap<>());
            Set<String> liveKeys = new HashSet<>();
            for (SealedRegions.SphereView view : snapshot) {
                liveKeys.add(view.key());
                Shell shell = shells.get(view.key());
                // 同 key 的球被重新展开（起止时间/几何变化）时，先拆旧壳再重建
                if (shell != null && !shell.matches(view)) {
                    clearShell(level, shell);
                    shell = null;
                }
                if (shell == null) {
                    shell = new Shell(level, view);
                    shells.put(view.key(), shell);
                }
                updateShell(level, shell, now);
            }
            // 球消失（领域溃散/换维度）→ 清空该壳全部方块
            shells.entrySet().removeIf(entry -> {
                if (liveKeys.contains(entry.getKey())) {
                    return false;
                }
                clearShell(level, entry.getValue());
                return true;
            });
            if (shells.isEmpty()) {
                SHELLS.remove(level);
            }
        }
        // 球集合变化立即下发；无变化则每 20t 兜底同步（客户端据此维护覆层缓存）
        syncClient(level, snapshot, now);
    }

    /**
     * 按快照向该维度玩家同步模块球。
     * 签名包含 key/圆心/半径/到期时间，集合变化立即发送；为空且从未发送时跳过。
     */
    private static void syncClient(ServerLevel level, List<SealedRegions.SphereView> snapshot, long now) {
        List<SealedRegions.SphereView> sorted = new ArrayList<>(snapshot);
        sorted.sort(Comparator.comparing(SealedRegions.SphereView::key));
        StringBuilder builder = new StringBuilder();
        for (SealedRegions.SphereView view : sorted) {
            builder.append(view.key()).append('|')
                    .append(view.cx()).append(',').append(view.cy()).append(',').append(view.cz())
                    .append(',').append(view.radius()).append(',').append(view.endTick())
                    .append(';');
        }
        String signature = builder.toString();
        String previous = LAST_SYNC_SIGNATURE.get(level);
        // 从未有球且当前仍无球：无需下发空包
        if (previous == null && signature.isEmpty()) {
            return;
        }
        Long lastTick = LAST_SYNC_TICK.get(level);
        boolean changed = !signature.equals(previous);
        boolean intervalElapsed = !signature.isEmpty()
                && (lastTick == null || now - lastTick >= SYNC_INTERVAL);
        if (changed || intervalElapsed) {
            LAST_SYNC_SIGNATURE.put(level, signature);
            LAST_SYNC_TICK.put(level, now);
            R67Network.syncModuleBarriersDimension(level);
        }
    }

    /** 推进单个壳：渐建与最后 100t 按比例崩溃。 */
    private static void updateShell(ServerLevel level, Shell shell, long now) {
        // 渐建：按已度过时间比例从待建列表放置结界
        if (!shell.pending.isEmpty()) {
            long elapsed = Math.max(0L, now - shell.startTick);
            int targetPlaced = elapsed >= BUILD_WINDOW
                    ? shell.total
                    : (int) (shell.total * (elapsed / (double) BUILD_WINDOW));
            placeBarrierBatch(level, shell, targetPlaced);
        }
        // 崩溃：仅 end>0 的球在最后 100t 按剩余比例从已放置列表尾部清除
        if (shell.endTick > 0L) {
            long remaining = Math.max(0L, shell.endTick - now);
            if (remaining <= COLLAPSE_WINDOW) {
                int target = (int) (shell.total * (remaining / (double) COLLAPSE_WINDOW));
                target = Math.max(0, Math.min(target, shell.placed.size()));
                while (shell.placed.size() > target) {
                    BlockPos pos = shell.placed.remove(shell.placed.size() - 1);
                    // 无条件清空；对已被创造破坏的位置重复 set air 幂等
                    level.setBlock(pos, Blocks.AIR.defaultBlockState(), 2);
                }
            }
        }
    }

    /** 从待建列表放置结界方块直到达到目标数量；只替换空气/可替换方块。 */
    private static void placeBarrierBatch(ServerLevel level, Shell shell, int targetPlaced) {
        BlockState barrierState = R67Blocks.DOMAIN_BARRIER_67.get().defaultBlockState();
        while (shell.placed.size() < targetPlaced && !shell.pending.isEmpty()) {
            BlockPos pos = shell.pending.remove(0);
            BlockState existing = level.getBlockState(pos);
            if ((existing.isAir() || existing.canBeReplaced())
                    && level.setBlock(pos, barrierState, 2)) {
                shell.placed.add(pos);
            }
        }
    }

    /** 清空单个壳：已放置方块置 air，待建列表丢弃；重复调用幂等。 */
    private static void clearShell(ServerLevel level, Shell shell) {
        for (BlockPos pos : shell.placed) {
            level.setBlock(pos, Blocks.AIR.defaultBlockState(), 2);
        }
        shell.placed.clear();
        shell.pending.clear();
    }

    /**
     * 查询该方块是否属于某个模块壳，返回球主人 UUID；否则 null。
     * DomainProtectionEvents 用它识别壳方块，保证生存不可破、创造可破。
     */
    public static UUID findBarrierOwner(ServerLevel level, BlockPos pos) {
        synchronized (SHELLS) {
            Map<String, Shell> shells = SHELLS.get(level);
            if (shells == null) {
                return null;
            }
            for (Shell shell : shells.values()) {
                if (shell.placed.contains(pos) || shell.pending.contains(pos)) {
                    return shell.owner;
                }
            }
            return null;
        }
    }

    /** 收集球壳上可替换方块坐标（与主 DomainManager 同规则）。 */
    private static List<BlockPos> collectBarrierPositions(ServerLevel level,
                                                          SealedRegions.SphereView view) {
        List<BlockPos> positions = new ArrayList<>();
        // 模块球半径均为整数，取 floor 与主模块的 int 半径扫描一致
        int r = Mth.floor(view.radius());
        int cx = Mth.floor(view.cx());
        int cy = Mth.floor(view.cy());
        int cz = Mth.floor(view.cz());
        for (int x = cx - r; x <= cx + r; x++) {
            for (int y = cy - r; y <= cy + r; y++) {
                for (int z = cz - r; z <= cz + r; z++) {
                    double dx = x + 0.5D - view.cx();
                    double dy = y + 0.5D - view.cy();
                    double dz = z + 0.5D - view.cz();
                    double distance = Math.sqrt(dx * dx + dy * dy + dz * dz);
                    if (distance < view.radius() - INNER_OFFSET
                            || distance > view.radius() + OUTER_OFFSET) {
                        continue;
                    }
                    if (y < level.getMinBuildHeight() || y >= level.getMaxBuildHeight()) {
                        continue;
                    }
                    BlockPos pos = new BlockPos(x, y, z);
                    BlockState existing = level.getBlockState(pos);
                    // 只替换空气/可替换方块，避免破坏地形与建筑
                    if (!existing.isAir() && !existing.canBeReplaced()) {
                        continue;
                    }
                    positions.add(pos);
                }
            }
        }
        return positions;
    }

    /** 单个模块球的壳运行期状态。 */
    private static final class Shell {
        private final UUID owner;
        private final double cx;
        private final double cy;
        private final double cz;
        private final double radius;
        private final long startTick;
        private final long endTick;
        /** 待渐建坐标。 */
        private final List<BlockPos> pending;
        /** 已放置坐标（尾部优先崩溃）。 */
        private final List<BlockPos> placed = new ArrayList<>();
        /** 初始收集总数，用于按比例计算渐建/崩溃目标。 */
        private final int total;

        private Shell(ServerLevel level, SealedRegions.SphereView view) {
            this.owner = view.owner();
            this.cx = view.cx();
            this.cy = view.cy();
            this.cz = view.cz();
            this.radius = view.radius();
            this.startTick = view.startTick();
            this.endTick = view.endTick();
            this.pending = collectBarrierPositions(level, view);
            this.total = this.pending.size();
        }

        /** 同一 key 的球是否仍为同一轮展开。 */
        private boolean matches(SealedRegions.SphereView view) {
            return startTick == view.startTick()
                    && endTick == view.endTick()
                    && Double.compare(cx, view.cx()) == 0
                    && Double.compare(cy, view.cy()) == 0
                    && Double.compare(cz, view.cz()) == 0
                    && Double.compare(radius, view.radius()) == 0;
        }
    }
}
