package com.restaurant67.neoforge;

import com.restaurant67.neoforge.network.R67Network;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * 简易领域数据与运行期控制（#4）。
 *
 * <p>玩家使用「简易领域符」后记录一个简易领域，圆心<b>每 tick 跟随持有者实时脚底位置</b>：
 * integrity 从 1.0 开始随时间衰减，有效半径 = baseRadius * integrity，降到 0 即失效。
 * 默认缓慢衰减；若持有者正处在他人领域内并因此中和必中，则快速衰减。
 *
 * <p>数据按维度各自保存，随存档持久化；客户端通过 {@code SimpleDomainSyncPacket}
 * 获得实时圆心与半径，用于绘制脚底白色粒子圆环。
 */
public final class SimpleDomainManager extends SavedData {

    private static final String DATA_NAME = "restaurant67_simple_domains";
    private static final String TAG_DOMAINS = "Domains";

    /** 简易领域基础半径（格）。 */
    public static final int BASE_RADIUS = 3;
    /** 在他人领域内中和必中时的快速衰减（每 tick）。 */
    private static final double FAST_DECAY = 0.02D;
    /** 常规缓慢衰减（每 tick）。 */
    private static final double SLOW_DECAY = 0.002D;
    /** 圆心静止时的客户端同步间隔（tick）；圆心移动时每 tick 立即同步。 */
    private static final long SYNC_INTERVAL = 5L;
    /** 判定圆心移动的最小距离，避免浮点噪声引发无谓同步。 */
    private static final double MOVE_EPSILON = 1.0E-4D;

    /** owner UUID -> 简易领域。每个玩家同一时间至多一个。 */
    private final Map<UUID, SimpleDomainState> active = new HashMap<>();

    /** 上次向客户端广播的 gameTime；0 保证新载入后首个 tick 立即同步。 */
    private long lastSyncTick;

    public SimpleDomainManager() {
    }

    /** 取（或创建）该维度对应的简易领域数据（1.21.1 使用 SavedData.Factory）。 */
    public static SimpleDomainManager get(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(
                new SavedData.Factory<>(SimpleDomainManager::new, SimpleDomainManager::load, null),
                DATA_NAME);
    }

    /**
     * 激活简易领域：圆心取玩家脚底，integrity=1.0，baseRadius=3。
     *
     * @return false 表示该玩家已有活跃简易领域
     */
    public boolean activate(ServerPlayer player) {
        UUID ownerId = player.getUUID();
        if (active.containsKey(ownerId) || player.isSpectator() || player.isDeadOrDying()) {
            return false;
        }
        ServerLevel level = player.serverLevel();
        active.put(ownerId, new SimpleDomainState(
                ownerId,
                level.dimension().location().toString(),
                player.getX(), player.getY(), player.getZ(),
                BASE_RADIUS,
                level.getGameTime()));
        setDirty();
        R67Network.syncSimpleDimension(level);
        return true;
    }

    public boolean hasActive(UUID owner) {
        return active.containsKey(owner);
    }

    /** 实体坐标是否位于任一活跃简易领域的有效圆内。 */
    public boolean contains(double x, double y, double z) {
        for (SimpleDomainState state : active.values()) {
            if (state.contains(x, y, z)) {
                return true;
            }
        }
        return false;
    }

    /** 当前活跃简易领域只读快照，供网络同步汇总。 */
    public List<SimpleDomainState> activeDomains() {
        return new ArrayList<>(active.values());
    }

    /** 服务端每 tick 驱动：校验持有者、衰减完整度、失效清理与定时同步。 */
    public void tick(MinecraftServer server, ServerLevel level) {
        if (active.isEmpty()) {
            return;
        }
        long now = level.getGameTime();
        boolean removed = false;
        boolean centerMoved = false;
        for (SimpleDomainState state : new ArrayList<>(active.values())) {
            ServerPlayer owner = server.getPlayerList().getPlayer(state.owner);
            // 持有者离线/死亡/换维度：简易领域立即失效
            if (owner == null || owner.isDeadOrDying() || owner.level() != level) {
                active.remove(state.owner);
                removed = true;
                continue;
            }
            // 圆心每 tick = 使用者实时脚底；中和判定与客户端粒子圈都读取该实时中心
            double feetX = owner.getX();
            double feetY = owner.getY();
            double feetZ = owner.getZ();
            if (Math.abs(feetX - state.cx) > MOVE_EPSILON
                    || Math.abs(feetY - state.cy) > MOVE_EPSILON
                    || Math.abs(feetZ - state.cz) > MOVE_EPSILON) {
                centerMoved = true;
            }
            state.cx = feetX;
            state.cy = feetY;
            state.cz = feetZ;
            // 处在他人领域内时正在中和必中，完整度快速下降（使用实时坐标）
            boolean neutralizing = DomainManager.get(level).isInsideOtherDomain(
                    state.owner, owner.getX(), owner.getY(), owner.getZ());
            state.integrity -= neutralizing ? FAST_DECAY : SLOW_DECAY;
            if (state.integrity <= 0.0D) {
                active.remove(state.owner);
                removed = true;
                owner.displayClientMessage(
                        Component.translatable("message.restaurant67.simple_domain_end"), true);
                level.playSound(null, owner.getX(), owner.getY(), owner.getZ(),
                        R67Sounds.DOMAIN_CLOSE.get(), SoundSource.PLAYERS, 0.6F, 1.6F);
            }
        }
        if (removed) {
            setDirty();
            R67Network.syncSimpleDimension(level);
            lastSyncTick = now;
        } else if (centerMoved || now - lastSyncTick >= SYNC_INTERVAL) {
            // 圆心移动时每 tick 下发实时中心；静止时按间隔同步半径（完整度持续变化）
            setDirty();
            R67Network.syncSimpleDimension(level);
            lastSyncTick = now;
        }
    }

    /** 服务端每 tick 末尾统一驱动所有维度。 */
    public static void tickAll(MinecraftServer server) {
        if (!server.isRunning()) {
            return;
        }
        for (ServerLevel level : server.getAllLevels()) {
            SimpleDomainManager manager = get(level);
            if (!manager.active.isEmpty()) {
                manager.tick(server, level);
            }
        }
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        ListTag list = new ListTag();
        for (SimpleDomainState state : active.values()) {
            CompoundTag entry = new CompoundTag();
            entry.putUUID("Owner", state.owner);
            entry.putString("Dimension", state.dimension);
            entry.putDouble("CX", state.cx);
            entry.putDouble("CY", state.cy);
            entry.putDouble("CZ", state.cz);
            entry.putInt("BaseRadius", state.baseRadius);
            entry.putLong("StartTick", state.startTick);
            entry.putDouble("Integrity", state.integrity);
            list.add(entry);
        }
        tag.put(TAG_DOMAINS, list);
        return tag;
    }

    public static SimpleDomainManager load(CompoundTag tag, HolderLookup.Provider registries) {
        SimpleDomainManager manager = new SimpleDomainManager();
        ListTag list = tag.getList(TAG_DOMAINS, Tag.TAG_COMPOUND);
        for (int i = 0; i < list.size(); i++) {
            CompoundTag entry = list.getCompound(i);
            UUID owner = entry.getUUID("Owner");
            int baseRadius = entry.getInt("BaseRadius");
            manager.active.put(owner, new SimpleDomainState(
                    owner,
                    entry.getString("Dimension"),
                    entry.getDouble("CX"),
                    entry.getDouble("CY"),
                    entry.getDouble("CZ"),
                    baseRadius > 0 ? baseRadius : BASE_RADIUS,
                    entry.getLong("StartTick"),
                    entry.getDouble("Integrity")));
        }
        return manager;
    }

    /** 单个简易领域状态。 */
    public static final class SimpleDomainState {
        public final UUID owner;
        public final String dimension;
        /** 实时圆心（每 tick 跟随持有者脚底，非激活点）。 */
        public double cx;
        public double cy;
        public double cz;
        public final int baseRadius;
        public final long startTick;
        /** 完整度：1.0 = 满，<=0 失效。 */
        public double integrity;

        public SimpleDomainState(UUID owner, String dimension, double cx, double cy, double cz,
                                 int baseRadius, long startTick) {
            this(owner, dimension, cx, cy, cz, baseRadius, startTick, 1.0D);
        }

        public SimpleDomainState(UUID owner, String dimension, double cx, double cy, double cz,
                                 int baseRadius, long startTick, double integrity) {
            this.owner = owner;
            this.dimension = dimension;
            this.cx = cx;
            this.cy = cy;
            this.cz = cz;
            this.baseRadius = baseRadius;
            this.startTick = startTick;
            this.integrity = integrity;
        }

        /** 有效半径 = baseRadius * integrity。 */
        public double radius() {
            return Math.max(0.0D, baseRadius * integrity);
        }

        /** 球形范围判定（简易领域为圆球，粒子环取脚底水平面）。 */
        public boolean contains(double x, double y, double z) {
            if (integrity <= 0.0D) {
                return false;
            }
            double r = radius();
            double dx = x - cx;
            double dy = y - cy;
            double dz = z - cz;
            return dx * dx + dy * dy + dz * dz <= r * r;
        }
    }
}
