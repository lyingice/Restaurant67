package com.restaurant67.neoforge.sorcery;

import com.restaurant67.common.R67Constants;
import com.restaurant67.neoforge.R67Sounds;
import com.restaurant67.neoforge.SealedRegions;
import com.restaurant67.neoforge.SureHitNeutralizer;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.AABB;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * 奇异法术的普通非规则领域（§E）：无专属规则，必中效果仅「加速消化系统」。
 *
 * <p>封闭式把结界球注册进 {@link SealedRegions}（type="sorcery"），
 * 由共享 DomainProtectionEvents 统一保护；开放式半径×2、无结界。
 * 持续 60 秒，到期/持有者离线死亡即溃散。数据按维度 SavedData 持久化。
 */
public final class SorceryDomainManager extends SavedData {

    private static final String DATA_NAME = "restaurant67_sorcery_domains";
    private static final String TAG_DOMAINS = "Domains";
    /** SealedRegions 中的领域类型标识。 */
    public static final String REGION_TYPE = "sorcery";

    /** 领域持续（tick）：1200 = 60 秒。 */
    public static final int DURATION_TICKS = 1200;
    /**
     * 展开领域后的惩罚冷却（tick）：600 = 30 秒。
     *
     * <p>冷却期间道具的<b>基础功能</b>（加速消化）不可用，只保留蹲下右键查看面板——
     * 展开领域是透支术式的行为，代价就是这 30 秒里你没法再靠加速消化打消耗。
     */
    public static final int DOMAIN_COOLDOWN_TICKS = 600;
    /** 封闭式半径（格）。 */
    public static final int CLOSED_RADIUS = R67Constants.DEFAULT_RADIUS;
    /** 开放式半径（格）：封闭×2。 */
    public static final int OPEN_RADIUS = CLOSED_RADIUS * 2;
    /** 必中脉冲间隔（tick）：100 = 5 秒。 */
    private static final int PULSE_INTERVAL = 100;

    /** owner UUID -> 领域。每玩家全局至多一个。 */
    private final Map<UUID, SorceryDomainState> active = new HashMap<>();

    public SorceryDomainManager() {
    }

    /** 取（或创建）该维度对应的奇异领域数据（1.21.1 使用 SavedData.Factory）。 */
    public static SorceryDomainManager get(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(
                new SavedData.Factory<>(SorceryDomainManager::new, SorceryDomainManager::load, null),
                DATA_NAME);
    }

    /** 跨维度全局活跃判定（每玩家至多一个奇异领域）。 */
    /** 供 DomainClash 汇总：当前活跃领域 owner 快照。 */
    public java.util.Set<UUID> activeOwners() {
        return new java.util.HashSet<>(active.keySet());
    }

    /** 供 DomainClash：该 owner 领域的对抗快照（完整度 = 剩余时间比例）。 */
    public com.restaurant67.neoforge.DomainClash.Snapshot snapshot(ServerLevel level, UUID owner) {
        SorceryDomainState s = active.get(owner);
        if (s == null) {
            return null;
        }
        long now = level.getGameTime();
        long start = s.startTick;
        long total = Math.max(1L, s.endTick - start);
        long left = Math.max(0L, s.endTick - now);
        return new com.restaurant67.neoforge.DomainClash.Snapshot(
                owner, s.cx, s.cy, s.cz, s.radius, (double) left / (double) total, s.open);
    }

    public static boolean hasActiveGlobal(MinecraftServer server, UUID owner) {
        for (ServerLevel level : server.getAllLevels()) {
            if (get(level).active.containsKey(owner)) {
                return true;
            }
        }
        return false;
    }

    /**
     * 展开领域：以玩家脚底为球心，展开瞬间对球内生物施加一次必中。
     *
     * @return false 表示该玩家已有活跃奇异领域（或不可展开）
     */
    public boolean deploy(ServerPlayer player, boolean open) {
        MinecraftServer server = player.getServer();
        if (server == null || player.isSpectator() || player.isDeadOrDying()
                || hasActiveGlobal(server, player.getUUID())) {
            return false;
        }
        ServerLevel level = player.serverLevel();
        int radius = open ? OPEN_RADIUS : CLOSED_RADIUS;
        SorceryDomainState state = new SorceryDomainState(
                player.getUUID(), level.dimension().location().toString(),
                player.getX(), player.getY(), player.getZ(),
                radius, open, level.getGameTime(), level.getGameTime() + DURATION_TICKS);
        active.put(state.owner, state);
        if (!open) {
            SealedRegions.addSphere(level, state.owner, REGION_TYPE,
                    state.cx, state.cy, state.cz, state.radius,
                    state.startTick, state.endTick);
        }
        // 展开瞬间的必中脉冲
        pulse(level, state, SorceryCaster.DIGEST_DURATION_TICKS, SorceryCaster.DIGEST_AMPLIFIER);
        setDirty();
        player.displayClientMessage(
                Component.translatable("message.restaurant67.sorcery.domain_on"), true);
        level.playSound(null, state.cx, state.cy, state.cz,
                R67Sounds.DOMAIN_OPEN.get(), SoundSource.PLAYERS, 0.8F, 1.2F);
        com.restaurant67.neoforge.R67Advancements.award(player, "sorcery_domain");
        return true;
    }

    /** 快速关闭：owner -> 关闭截止 tick。 */
    private final java.util.Map<UUID, Long> fastCloseUntil = new java.util.HashMap<>();

    /** 蹲下右键手动收领域：3 秒内完整度线性压到 0 后溃散。 */
    public boolean startFastClose(ServerLevel level, UUID owner) {
        if (!active.containsKey(owner)) {
            return false;
        }
        SorceryDomainState s = active.get(owner);
        long span = Math.max(20L, (s.endTick - s.startTick) / com.restaurant67.neoforge.DomainManager.FAST_CLOSE_SPEED);
        fastCloseUntil.put(owner, level.getGameTime() + span);
        setDirty();
        return true;
    }

    /** 服务端每 tick 驱动：到期/持有者失效清理、周期必中脉冲与粒子环。 */
    public void tick(MinecraftServer server, ServerLevel level) {
        if (active.isEmpty()) {
            return;
        }
        long now = level.getGameTime();
        for (SorceryDomainState state : new ArrayList<>(active.values())) {
            ServerPlayer owner = server.getPlayerList().getPlayer(state.owner);
            // 持有者离线/死亡/换维度：领域立即溃散
            if (owner == null || owner.isDeadOrDying() || owner.level() != level) {
                collapse(level, state, false);
                continue;
            }
            if (now >= state.endTick) {
                collapse(level, state, true);
                continue;
            }
            // 快速关闭：完整度线性压到 0
            Long closeEnd = fastCloseUntil.get(state.owner);
            if (closeEnd != null) {
                if (now >= closeEnd) {
                    fastCloseUntil.remove(state.owner);
                    collapse(level, state, true);
                    continue;
                }
                long remain = state.endTick - now;
                long steps = Math.max(1L, closeEnd - now);
                long cut = Math.max(1L, remain / steps);
                SorceryDomainState closing = new SorceryDomainState(state.owner, state.dimension,
                        state.cx, state.cy, state.cz, state.radius, state.open,
                        state.startTick, now + Math.max(0L, remain - cut));
                active.put(state.owner, closing);
                state = closing;
            }
            if ((now - state.startTick) % PULSE_INTERVAL == 0L) {
                pulse(level, state, 120, 0);
            }
            // 封闭式脚底粒子环（每 10 tick 一圈）
            if (!state.open && now % 10L == 0L) {
                ringParticles(level, state);
            }
        }
    }

    /** 必中脉冲：球内除持有者外的生物，先查 SureHitNeutralizer 再施加反胃+饥饿。 */
    private void pulse(ServerLevel level, SorceryDomainState state, int duration, int amplifier) {
        // 领域对撞：被更强的领域压制时，必中脉冲打不出去
        if (com.restaurant67.neoforge.DomainClash.isSuppressed(level, state.owner)) {
            return;
        }
        // 领域持有者（用于腹泻/空腹的反馈文案）；离线时为 null
        ServerPlayer owner = level.getServer() == null
                ? null : level.getServer().getPlayerList().getPlayer(state.owner);
        double r = state.radius;
        AABB box = new AABB(state.cx - r, state.cy - r, state.cz - r,
                state.cx + r, state.cy + r, state.cz + r);
        List<LivingEntity> targets = level.getEntitiesOfClass(LivingEntity.class, box,
                e -> e.isAlive() && !e.isSpectator() && !e.getUUID().equals(state.owner));
        for (LivingEntity target : targets) {
            double dx = target.getX() - state.cx;
            double dy = target.getY() - state.cy;
            double dz = target.getZ() - state.cz;
            if (dx * dx + dy * dy + dz * dz > r * r) {
                continue;
            }
            if (SureHitNeutralizer.isNeutralized(level, target)) {
                continue;
            }
            // 脉冲不播累计进度，避免每 5 秒刷屏
            SorceryCaster.applyDigest(target, duration, amplifier, owner, false);
        }
    }

    /**
     * 实体是否处在（任一玩家的）奇异法术领域球内。
     * 供 {@link SorceryDigestData} 判定「领域内腹泻 → 暂时失去 AI」。
     */
    public static boolean isInsideDomain(ServerLevel level, LivingEntity entity) {
        SorceryDomainManager manager = get(level);
        if (manager.active.isEmpty()) {
            return false;
        }
        String dim = level.dimension().location().toString();
        double x = entity.getX();
        double y = entity.getY();
        double z = entity.getZ();
        for (SorceryDomainState state : manager.active.values()) {
            if (!state.dimension.equals(dim)) {
                continue;
            }
            double dx = x - state.cx;
            double dy = y - state.cy;
            double dz = z - state.cz;
            if (dx * dx + dy * dy + dz * dz <= (double) state.radius * state.radius) {
                return true;
            }
        }
        return false;
    }

    private void ringParticles(ServerLevel level, SorceryDomainState state) {
        int points = 32;
        for (int i = 0; i < points; i++) {
            double angle = Math.PI * 2.0D * i / points;
            double px = state.cx + Math.cos(angle) * state.radius;
            double pz = state.cz + Math.sin(angle) * state.radius;
            level.sendParticles(ParticleTypes.END_ROD, px, state.cy + 0.1D, pz, 1, 0, 0, 0, 0);
        }
    }

    private void collapse(ServerLevel level, SorceryDomainState state, boolean notify) {
        // 幂等：重复调用时不要重复播报、重复上冷却
        if (!active.containsKey(state.owner)) {
            return;
        }
        // 清掉快速关闭标记，避免下次展开被旧时间戳秒掉
        fastCloseUntil.remove(state.owner);
        active.remove(state.owner);
        if (!state.open) {
            SealedRegions.removeSphere(level, state.owner, REGION_TYPE);
        }
        setDirty();
        level.playSound(null, state.cx, state.cy, state.cz,
                R67Sounds.DOMAIN_CLOSE.get(), SoundSource.PLAYERS, 0.6F, 1.4F);
        // 领域冷却在「结束」时才施加，不是展开瞬间
        ServerPlayer closer = level.getServer().getPlayerList().getPlayer(state.owner);
        if (closer != null) {
            closer.getCooldowns().addCooldown(
                    com.restaurant67.neoforge.sorcery.SorceryRegistry.SORCERY_SPELL.get(),
                    DOMAIN_COOLDOWN_TICKS);
            if (notify) {
                closer.displayClientMessage(
                        Component.translatable("message.restaurant67.sorcery.domain_end"), true);
            }
        }
    }

    /** 服务端每 tick 末尾统一驱动所有维度（由 SorceryEvents 调用）。 */
    public static void tickAll(MinecraftServer server) {
        if (!server.isRunning()) {
            return;
        }
        for (ServerLevel level : server.getAllLevels()) {
            SorceryDomainManager manager = get(level);
            if (!manager.active.isEmpty()) {
                manager.tick(server, level);
            }
        }
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        ListTag list = new ListTag();
        for (SorceryDomainState state : active.values()) {
            CompoundTag entry = new CompoundTag();
            entry.putUUID("Owner", state.owner);
            entry.putString("Dimension", state.dimension);
            entry.putDouble("CX", state.cx);
            entry.putDouble("CY", state.cy);
            entry.putDouble("CZ", state.cz);
            entry.putInt("Radius", state.radius);
            entry.putBoolean("Open", state.open);
            entry.putLong("StartTick", state.startTick);
            entry.putLong("EndTick", state.endTick);
            list.add(entry);
        }
        tag.put(TAG_DOMAINS, list);
        return tag;
    }

    public static SorceryDomainManager load(CompoundTag tag, HolderLookup.Provider registries) {
        SorceryDomainManager manager = new SorceryDomainManager();
        ListTag list = tag.getList(TAG_DOMAINS, Tag.TAG_COMPOUND);
        for (int i = 0; i < list.size(); i++) {
            CompoundTag entry = list.getCompound(i);
            UUID owner = entry.getUUID("Owner");
            int radius = entry.getInt("Radius");
            manager.active.put(owner, new SorceryDomainState(
                    owner,
                    entry.getString("Dimension"),
                    entry.getDouble("CX"),
                    entry.getDouble("CY"),
                    entry.getDouble("CZ"),
                    radius > 0 ? radius : CLOSED_RADIUS,
                    entry.getBoolean("Open"),
                    entry.getLong("StartTick"),
                    entry.getLong("EndTick")));
        }
        return manager;
    }

    /** 单个奇异领域状态（普通非规则领域）。 */
    public static final class SorceryDomainState {
        public final UUID owner;
        public final String dimension;
        public final double cx;
        public final double cy;
        public final double cz;
        public final int radius;
        public final boolean open;
        public final long startTick;
        public final long endTick;

        public SorceryDomainState(UUID owner, String dimension, double cx, double cy, double cz,
                                  int radius, boolean open, long startTick, long endTick) {
            this.owner = owner;
            this.dimension = dimension;
            this.cx = cx;
            this.cy = cy;
            this.cz = cz;
            this.radius = radius;
            this.open = open;
            this.startTick = startTick;
            this.endTick = endTick;
        }
    }
}
