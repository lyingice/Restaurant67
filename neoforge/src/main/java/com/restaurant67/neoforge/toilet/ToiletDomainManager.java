package com.restaurant67.neoforge.toilet;

import com.restaurant67.common.R67Constants;
import com.restaurant67.neoforge.R67Chat;
import com.restaurant67.neoforge.R67Sounds;
import com.restaurant67.neoforge.SealedRegions;
import com.restaurant67.neoforge.SureHitNeutralizer;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.AABB;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * 无限手套领域数据与运行期控制（原「扎啤石螺母/公厕」模块，包名沿用 toilet）。
 *
 * <p>owner-keyed SavedData，每维度一份。展开时：
 * <ol>
 *   <li>封闭式向 {@link SealedRegions} 注册 type="toilet" 的结界球（lead 的 DomainProtectionEvents 统一保护）；</li>
 *   <li>之后每隔 {@link ToiletConfig#snapIntervalTicks()} tick 自动「打响指」结算一次，
 *       只对领域球内的生物逐个掷概率，命中则直接抹去（forceKill）；</li>
 *   <li>结算前先查 {@link SureHitNeutralizer#isNeutralized}，被中和的目标跳过该次必中。</li>
 * </ol>
 *
 * <p>公厕/黄金巨蟒/围观实体与「围观满 5 人社死」整套逻辑已删除：
 * 必中不再硬控目标，改为按概率当场抹去，且**只在领域球内生效**。
 * 每次术式发动前还要过一道「灭建国人脸识别」（见 {@link #cast}），失败则本次不生效。
 *
 * <p>溃散（到期/使用者离线/死亡/换维度）时 removeSphere 并清理状态。
 */
public final class ToiletDomainManager extends SavedData {

    private static final String DATA_NAME = "restaurant67_toilet_domains";
    private static final String TAG_DOMAINS = "Domains";

    /** SealedRegions 聚合用的领域类型键（保持旧值，避免 ModuleBarrierShells 语义变化）。 */
    public static final String SEAL_TYPE = "toilet";

    /** 单维度同时活跃领域上限（防滥用）。 */
    private static final int MAX_ACTIVE = 8;

    /** 复用既有 wang_pei 伤害类型（已在 bypass 标签中），避免新增共享伤害类型文件。 */
    private static final ResourceKey<DamageType> WANG_PEI = ResourceKey.create(
            Registries.DAMAGE_TYPE,
            ResourceLocation.fromNamespaceAndPath(R67Constants.MOD_ID, "wang_pei"));

    /** owner UUID -> 领域状态。每玩家全局至多一个。 */
    private final Map<UUID, ToiletDomainState> active = new HashMap<>();

    public ToiletDomainManager() {
    }

    /** 取（或创建）该维度对应的领域数据（1.21.1 使用 SavedData.Factory）。 */
    public static ToiletDomainManager get(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(
                new SavedData.Factory<>(ToiletDomainManager::new, ToiletDomainManager::load, null),
                DATA_NAME);
    }

    /** 供 DomainClash 汇总：当前活跃领域 owner 快照。 */
    public java.util.Set<UUID> activeOwners() {
        return new java.util.HashSet<>(active.keySet());
    }

    /** 供 DomainClash：该 owner 领域的对抗快照（完整度 = 剩余时间比例）。 */
    public com.restaurant67.neoforge.DomainClash.Snapshot snapshot(ServerLevel level, UUID owner) {
        ToiletDomainState s = active.get(owner);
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

    public boolean hasActive(UUID owner) {
        return active.containsKey(owner);
    }

    /** 跨维度判定该 owner 是否已有活跃领域。 */
    public static boolean hasActiveGlobal(MinecraftServer server, UUID owner) {
        return findGlobal(server, owner) != null;
    }

    /** 跨维度查找该 owner 的活跃领域状态；不存在返回 null。 */
    private static ToiletDomainState findGlobal(MinecraftServer server, UUID owner) {
        for (ServerLevel level : server.getAllLevels()) {
            ToiletDomainState state = get(level).active.get(owner);
            if (state != null) {
                return state;
            }
        }
        return null;
    }

    /** 当前活跃领域只读快照，供网络同步汇总。 */
    public List<ToiletDomainState> activeDomains() {
        return new ArrayList<>(active.values());
    }

    /** 一次术式发动的结果。 */
    public enum CastResult {
        /** 成功展开领域。 */
        DEPLOYED,
        /** 成功打响指（手动立即结算一次）。 */
        SNAPPED,
        /** 人脸识别未通过，本次术式完全不生效。 */
        FACE_FAILED,
        /** 领域内没有可结算的目标。 */
        NO_TARGET,
        /** 当前无法发动（已有领域在别的维度/本维度达到上限）。 */
        NOT_AVAILABLE
    }

    /**
     * 使用无限手套（物品右键入口）。
     *
     * <p>顺序：先做「灭建国人脸识别」→ 领域已在场则立即打响指，否则展开领域。
     *
     * @param open true=开放式（半径 ×2、无结界）；false=封闭式（注册 SealedRegions）
     */
    public CastResult cast(ServerPlayer owner, ServerLevel level, boolean open) {
        // 每次用手套都要过脸：识别失败则本次术式不生效
        if (!faceRecognized(level, owner)) {
            return CastResult.FACE_FAILED;
        }
        ToiletDomainState existing = findGlobal(level.getServer(), owner.getUUID());
        if (existing != null) {
            // 领域在别的维度：本维度无法打响指（换维度会在 tick 里溃散）
            if (!existing.dimension.equals(level.dimension().location().toString())) {
                return CastResult.NOT_AVAILABLE;
            }
            // 手动打响指：立即结算一次，并把自动结算的计时往后推
            existing.nextSnapTick = level.getGameTime() + ToiletConfig.snapIntervalTicks();
            setDirty();
            return snapSettle(level, existing) > 0 ? CastResult.SNAPPED : CastResult.NO_TARGET;
        }
        if (active.size() >= MAX_ACTIVE || !deploy(owner, level, open)) {
            return CastResult.NOT_AVAILABLE;
        }
        return CastResult.DEPLOYED;
    }

    /**
     * 灭建国人脸识别：按 {@link ToiletConfig#faceRecognitionFailChance()} 掷概率。
     *
     * <p>概率为 0 视为关闭人脸识别，直接通过且不播报。
     *
     * @return true=识别通过（术式照常发动）；false=未通过（本次术式不生效）
     */
    private static boolean faceRecognized(ServerLevel level, ServerPlayer owner) {
        int failChance = ToiletConfig.faceRecognitionFailChance();
        if (failChance <= 0) {
            return true;
        }
        if (owner.getRandom().nextInt(100) < failChance) {
            owner.displayClientMessage(
                    Component.translatable("message.restaurant67.toilet.face_fail"), true);
            return false;
        }
        // 识通过只提示使用者本人；全维度广播改到「展开领域」时播一次，避免打响指时刷屏
        owner.displayClientMessage(
                Component.translatable("message.restaurant67.toilet.face_ok"), true);
        return true;
    }

    /**
     * 展开领域（底层实现，不做人脸识别）。
     *
     * <p>人脸识别在 {@link #cast} 内完成；本方法保留原签名供集成自检（DevSelfTest）直接调用，
     * 因此这里的返回值和展开行为是确定性的。
     *
     * @return false 表示已有活跃领域或本维度达到上限
     */
    public boolean deploy(ServerPlayer owner, ServerLevel level, boolean open) {
        UUID ownerId = owner.getUUID();
        if (hasActiveGlobal(level.getServer(), ownerId) || active.size() >= MAX_ACTIVE) {
            return false;
        }
        long now = level.getGameTime();
        int radius = ToiletConfig.baseRadius() * (open ? 2 : 1);
        long endTick = now + ToiletConfig.durationTicks();
        ToiletDomainState state = new ToiletDomainState(
                ownerId, level.dimension().location().toString(),
                owner.getX(), owner.getY(), owner.getZ(),
                radius, now, endTick, open);
        state.nextSnapTick = now + ToiletConfig.snapIntervalTicks();
        active.put(ownerId, state);
        setDirty();

        // 封闭式结界球：交给 lead 的 DomainProtectionEvents 统一保护
        if (!open) {
            SealedRegions.addSphere(level, ownerId, SEAL_TYPE, state.cx, state.cy, state.cz, radius,
                    state.startTick, state.endTick);
        }
        R67Chat.sayAsPlayer(level, owner, "无限手套！领域展开——");
        broadcast(level, Component.translatable("message.restaurant67.toilet.face_ok_broadcast",
                owner.getDisplayName()));
        owner.displayClientMessage(Component.translatable(
                open ? "message.restaurant67.toilet.on_open" : "message.restaurant67.toilet.on"), true);
        level.playSound(null, state.cx, state.cy, state.cz,
                R67Sounds.DOMAIN_OPEN.get(), SoundSource.PLAYERS, 0.8F, 0.8F);
        com.restaurant67.neoforge.R67Advancements.award(owner, "zhapi_domain");
        ToiletNetwork.syncDimension(level);
        return true;
    }

    /** 服务端每 tick 驱动：溃散判定与周期性打响指。 */
    /** 快速关闭：owner -> 关闭截止 tick（3 秒内把完整度压到 0）。 */
    private final Map<UUID, Long> fastCloseUntil = new java.util.HashMap<>();

    /** 蹲下右键手动收领域：3 秒内完整度线性压到 0 后溃散。 */
    public boolean startFastClose(ServerLevel level, UUID owner) {
        if (!active.containsKey(owner)) {
            return false;
        }
        ToiletDomainState s = active.get(owner);
        long span = Math.max(20L, (s.endTick - s.startTick) / com.restaurant67.neoforge.DomainManager.FAST_CLOSE_SPEED);
        fastCloseUntil.put(owner, level.getGameTime() + span);
        setDirty();
        return true;
    }

    public void tick(MinecraftServer server, ServerLevel level) {
        if (active.isEmpty()) {
            return;
        }
        long now = level.getGameTime();
        for (ToiletDomainState state : new ArrayList<>(active.values())) {
            if (!active.containsKey(state.owner)) {
                continue;
            }
            ServerPlayer owner = server.getPlayerList().getPlayer(state.owner);
            // 使用者离线/死亡/换维度：立即溃散
            if (owner == null || owner.isDeadOrDying() || owner.level() != level) {
                collapse(level, state);
                continue;
            }
            if (now >= state.endTick) {
                collapse(level, state);
                continue;
            }
            // 快速关闭：完整度线性压到 0
            Long closeEnd = fastCloseUntil.get(state.owner);
            if (closeEnd != null) {
                if (now >= closeEnd) {
                    fastCloseUntil.remove(state.owner);
                    collapse(level, state);
                    continue;
                }
                long remain = state.endTick - now;
                long steps = Math.max(1L, closeEnd - now);
                long cut = Math.max(1L, remain / steps);
                ToiletDomainState closing = new ToiletDomainState(state.owner, state.dimension,
                        state.cx, state.cy, state.cz, state.radius, state.startTick,
                        now + Math.max(0L, remain - cut), state.open);
                closing.nextSnapTick = state.nextSnapTick;
                closing.kills = state.kills;
                active.put(state.owner, closing);
                state = closing;
            }
            // 周期性结算：每 snapIntervalTicks 对领域球内目标打响指
            if (now >= state.nextSnapTick) {
                state.nextSnapTick = now + ToiletConfig.snapIntervalTicks();
                setDirty();
                snapSettle(level, state);
            }
        }
    }

    /** 服务端每 tick 末尾统一驱动所有维度（由 ToiletEvents 调用）。 */
    public static void tickAll(MinecraftServer server) {
        if (!server.isRunning()) {
            return;
        }
        for (ServerLevel level : server.getAllLevels()) {
            ToiletDomainManager manager = get(level);
            if (!manager.active.isEmpty()) {
                manager.tick(server, level);
            }
        }
    }

    /** 溃散：移除结界球并清理状态。 */
    public void collapse(ServerLevel level, ToiletDomainState state) {
        // 幂等：重复调用（到期 + 持有者失效）时不要重复播报、重复上冷却
        if (!active.containsKey(state.owner)) {
            return;
        }
        // 清掉快速关闭标记，避免下次展开被旧时间戳秒掉
        fastCloseUntil.remove(state.owner);
        active.remove(state.owner);
        if (!state.open) {
            SealedRegions.removeSphere(level, state.owner, SEAL_TYPE);
        }
        setDirty();
        ToiletNetwork.syncDimension(level);
        level.playSound(null, state.cx, state.cy, state.cz,
                R67Sounds.DOMAIN_CLOSE.get(), SoundSource.PLAYERS, 0.7F, 0.7F);
        ServerPlayer owner = level.getServer().getPlayerList().getPlayer(state.owner);
        if (owner != null) {
            owner.displayClientMessage(
                    Component.translatable("message.restaurant67.toilet.collapse"), true);
            // 领域冷却在「结束」时才施加，不是展开瞬间
            owner.getCooldowns().addCooldown(
                    com.restaurant67.neoforge.toilet.ToiletItems.DRAFT_STONE_NUT.get(),
                    com.restaurant67.neoforge.toilet.ToiletConfig.cooldownTicks());
        }
    }

    // ------------------------------------------------------------------
    // 打响指结算
    // ------------------------------------------------------------------

    /**
     * 打响指：只对领域球内的目标逐个判定，每次结算每个目标独立掷一次概率。
     * 被 {@link SureHitNeutralizer} 中和的目标跳过本次必中。
     *
     * @return 本次被抹去的目标数量
     */
    private int snapSettle(ServerLevel level, ToiletDomainState state) {
        // 领域对撞：被更强的领域压制时，本次响指打不出去
        if (com.restaurant67.neoforge.DomainClash.isSuppressed(level, state.owner)) {
            ServerPlayer owner = level.getServer() == null ? null
                    : level.getServer().getPlayerList().getPlayer(state.owner);
            if (owner != null) {
                owner.displayClientMessage(
                        Component.translatable("message.restaurant67.clash.suppressed"), true);
            }
            return 0;
        }
        List<LivingEntity> targets = collectTargets(level, state);
        if (targets.isEmpty()) {
            return 0;
        }
        int chance = ToiletConfig.snapKillChance();
        List<LivingEntity> killed = new ArrayList<>();
        int neutralized = 0;
        for (LivingEntity target : targets) {
            // 必中前必须查中和：简易领域/落花之情可反制
            if (SureHitNeutralizer.isNeutralized(level, target)) {
                neutralized++;
                continue;
            }
            if (chance >= 100 || level.random.nextInt(100) < chance) {
                killed.add(target);
            }
        }
        for (LivingEntity target : killed) {
            forceKill(level, target);
        }
        if (!killed.isEmpty()) {
            state.kills += killed.size();
            setDirty();
            broadcastKills(level, killed);
            level.playSound(null, state.cx, state.cy, state.cz,
                    R67Sounds.DOMAIN_OPEN.get(), SoundSource.PLAYERS, 0.6F, 0.5F);
            ToiletNetwork.syncDimension(level);
        }
        if (neutralized > 0) {
            notifyNeutralized(level, state);
        }
        return killed.size();
    }

    /** 领域球内的可结算目标：严格在球内，排除使用者与旁观者。 */
    private static List<LivingEntity> collectTargets(ServerLevel level, ToiletDomainState state) {
        boolean affectPlayers = ToiletConfig.affectPlayers();
        double radius = state.radius;
        double radiusSqr = radius * radius;
        AABB box = new AABB(state.cx - radius, state.cy - radius, state.cz - radius,
                state.cx + radius, state.cy + radius, state.cz + radius);
        List<LivingEntity> targets = new ArrayList<>();
        for (LivingEntity living : level.getEntitiesOfClass(LivingEntity.class, box)) {
            if (living.getUUID().equals(state.owner) || !living.isAlive() || living.isSpectator()) {
                continue;
            }
            if (!affectPlayers && living instanceof ServerPlayer) {
                continue;
            }
            // 效果只对领域内生效：超出球面（AABB 角落）的目标不结算
            if (living.distanceToSqr(state.cx, state.cy, state.cz) > radiusSqr) {
                continue;
            }
            targets.add(living);
        }
        return targets;
    }

    /** 抹去战报：单个直接报名字，多个报数量 + 首个名字。 */
    private static void broadcastKills(ServerLevel level, List<LivingEntity> killed) {
        if (killed.size() == 1) {
            broadcast(level, Component.translatable("message.restaurant67.toilet.snap_kill",
                    killed.get(0).getDisplayName()));
        } else {
            broadcast(level, Component.translatable("message.restaurant67.toilet.snap_kill_multi",
                    killed.size(), killed.get(0).getDisplayName()));
        }
    }

    /** 提示使用者：本次有目标中和了必中。 */
    private static void notifyNeutralized(ServerLevel level, ToiletDomainState state) {
        ServerPlayer owner = level.getServer().getPlayerList().getPlayer(state.owner);
        if (owner != null) {
            owner.displayClientMessage(
                    Component.translatable("message.restaurant67.toilet.neutralized"), true);
        }
    }

    /** 强秒杀：复用 wang_pei（bypass 标签齐全）；若仍存活则 kill() 兜底。 */
    private static void forceKill(ServerLevel level, LivingEntity entity) {
        entity.stopRiding();
        DamageSource source = new DamageSource(level.registryAccess()
                .registryOrThrow(Registries.DAMAGE_TYPE)
                .getHolderOrThrow(WANG_PEI));
        entity.hurt(source, Float.MAX_VALUE);
        if (!entity.isDeadOrDying() && !entity.isRemoved()) {
            entity.kill();
        }
    }

    /** 向该维度所有玩家广播系统消息。 */
    private static void broadcast(ServerLevel level, Component message) {
        for (ServerPlayer player : level.players()) {
            player.sendSystemMessage(message);
        }
    }

    // ------------------------------------------------------------------
    // 持久化
    // ------------------------------------------------------------------

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        ListTag list = new ListTag();
        for (ToiletDomainState state : active.values()) {
            CompoundTag entry = new CompoundTag();
            entry.putUUID("Owner", state.owner);
            entry.putString("Dimension", state.dimension);
            entry.putDouble("CX", state.cx);
            entry.putDouble("CY", state.cy);
            entry.putDouble("CZ", state.cz);
            entry.putInt("Radius", state.radius);
            entry.putLong("StartTick", state.startTick);
            entry.putLong("EndTick", state.endTick);
            entry.putBoolean("Open", state.open);
            entry.putLong("NextSnapTick", state.nextSnapTick);
            entry.putInt("Kills", state.kills);
            list.add(entry);
        }
        tag.put(TAG_DOMAINS, list);
        return tag;
    }

    public static ToiletDomainManager load(CompoundTag tag, HolderLookup.Provider registries) {
        ToiletDomainManager manager = new ToiletDomainManager();
        ListTag list = tag.getList(TAG_DOMAINS, Tag.TAG_COMPOUND);
        for (int i = 0; i < list.size(); i++) {
            CompoundTag entry = list.getCompound(i);
            ToiletDomainState state = new ToiletDomainState(
                    entry.getUUID("Owner"),
                    entry.getString("Dimension"),
                    entry.getDouble("CX"), entry.getDouble("CY"), entry.getDouble("CZ"),
                    entry.getInt("Radius"), entry.getLong("StartTick"), entry.getLong("EndTick"),
                    entry.getBoolean("Open"));
            state.nextSnapTick = entry.getLong("NextSnapTick");
            state.kills = entry.getInt("Kills");
            manager.active.put(state.owner, state);
        }
        return manager;
    }

    /** 单个领域状态（无任何实体状态：本模块已不再生成实体）。 */
    public static final class ToiletDomainState {
        public final UUID owner;
        public final String dimension;
        public final double cx;
        public final double cy;
        public final double cz;
        public final int radius;
        public final long startTick;
        public final long endTick;
        public final boolean open;

        /** 下次自动打响指的 gameTime。 */
        public long nextSnapTick;
        /** 本领域累计抹去的目标数（仅用于网络同步展示）。 */
        public int kills;

        public ToiletDomainState(UUID owner, String dimension, double cx, double cy, double cz,
                                 int radius, long startTick, long endTick, boolean open) {
            this.owner = owner;
            this.dimension = dimension;
            this.cx = cx;
            this.cy = cy;
            this.cz = cz;
            this.radius = radius;
            this.startTick = startTick;
            this.endTick = endTick;
            this.open = open;
        }
    }
}