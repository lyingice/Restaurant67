package com.restaurant67.neoforge;

import com.restaurant67.common.DomainState;
import com.restaurant67.common.EatState;
import com.restaurant67.common.R67Constants;
import com.restaurant67.neoforge.network.R67Network;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.TagKey;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingChangeTargetEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/**
 * 领域数据与运行期控制。
 *
 * <p>每个维度各有一份 SavedData。控制分为三层，保证任何模组生物（含免疫效果的 boss）都被压制：
 * <ol>
 *   <li>效果层：diner_67 + 虚弱 + 发光；</li>
 *   <li>直接强制层：Mob 清目标、停寻路、清零速度、取消攻击性并冻结 NoAi；</li>
 *   <li>事件兜底层：目标改变置空、攻击取消、伤害归零（攻击者与受害者双侧）。</li>
 * </ol>
 *
 * <p>MVP2 在此基础上加入：餐桌实体、每 5 秒进食判定、15 秒死期强秒杀、
 * 封闭领域结界壳与开放领域。采用「捕获-冻结-还原」模型：进入领域的合格生物按 UUID 记入捕获集，
 * 此后每 tick 按 UUID 持续压制（不受半径限制），领域溃散时统一还原 NoAi、移除效果并清理餐桌。
 */
@EventBusSubscriber(modid = Restaurant67Mod.MODID)
public class DomainManager extends SavedData {

    private static final String DATA_NAME = "restaurant67_domains";
    private static final String TAG_DOMAINS = "Domains";
    private static final String TAG_CAPTURED = "CapturedEntities";
    private static final String TAG_NOAI_BACKUP = "NoAiBackup";
    private static final String TAG_COOLDOWNS = "CooldownUntil";
    private static final String TAG_BARRIERS = "Barriers";
    private static final String TAG_EAT_STATES = "EatStates";
    private static final String TAG_RELEASED = "ReleasedEntities";
    private static final String TAG_HEALTH_STATES = "HealthStates";
    private static final String TAG_GROUPS = "DomainGroups";

    private static final int EFFECT_DURATION = 60;
    private static final int EFFECT_REFRESH_THRESHOLD = 20;

    /** 15 秒（300 tick）无进食即死。 */
    private static final int STARVE_TICKS = 300;
    /** 进食判定间隔 5 秒（100 tick）。 */
    private static final int EAT_INTERVAL_TICKS = 100;
    /** 基础失败概率，实际为 0.025 * (level + 1)。 */
    private static final double EAT_FAIL_BASE = 0.025D;
    /**
     * 玩家专用进食失败基础概率：远高于其他实体（0.12 vs 0.025），
     * 实际为 {@code PLAYER_EAT_FAIL_BASE * (已吃口数 + 1)}，玩家越吃越难以下咽。
     */
    private static final double PLAYER_EAT_FAIL_BASE = 0.12D;
    /** 进石效果持续时间（刷新）。 */
    private static final int JINSHI_DURATION = 400;

    /** #3：老板血量检测间隔（tick）。 */
    private static final int HEALTH_CHECK_INTERVAL = 100;
    /** #3：血量比例中等跌落时缩短的领域时长（tick）。 */
    private static final long HEALTH_DROP_PENALTY_TICKS = 200L;
    /** #3：中等跌落阈值。 */
    private static final float HEALTH_DROP_THRESHOLD = 0.25F;
    /** #3：残血立即溃散阈值。 */
    private static final float HEALTH_COLLAPSE_THRESHOLD = 0.2F;

    /** 玩家完整吃完所需的成功进食次数（N 次成功→存活并免疫该领域）。 */
    public static final int PLAYER_MEAL_SUCCESSES = 3;

    /** 餐桌缩放基准：宽 0.6、高 1.8 的生物对应 scale=1。 */
    private static final double TABLE_BASE_WIDTH = 0.6D;
    private static final double TABLE_BASE_HEIGHT = 1.8D;
    private static final double TABLE_SCALE_MIN = 0.5D;
    private static final double TABLE_SCALE_MAX = 6.0D;
    /** 结界仅在领域最后 100tick(5s) 迅速崩溃，其余时间保持完整。 */
    private static final long BARRIER_COLLAPSE_WINDOW = 100L;
    /** 展开后结界渐建窗口（tick）：溃散倒放，逐步替换空气长满球壳。 */
    private static final long BARRIER_BUILD_WINDOW = 40L;

    /** 结界壳厚度：距离 ∈ [r-0.7, r+0.3]。 */
    private static final double BARRIER_INNER_OFFSET = 0.7D;
    private static final double BARRIER_OUTER_OFFSET = 0.3D;

    private static final TagKey<EntityType<?>> TAG_IMMUNE = TagKey.create(
            Registries.ENTITY_TYPE,
            ResourceLocation.fromNamespaceAndPath(R67Constants.MOD_ID, R67Constants.TAG_IMMUNE));
    private static final TagKey<EntityType<?>> TAG_CONTROLLABLE = TagKey.create(
            Registries.ENTITY_TYPE,
            ResourceLocation.fromNamespaceAndPath(R67Constants.MOD_ID, R67Constants.TAG_CONTROLLABLE));

    /** 自定义强秒杀伤害类型。 */
    private static final ResourceKey<DamageType> WANG_PEI = ResourceKey.create(
            Registries.DAMAGE_TYPE,
            ResourceLocation.fromNamespaceAndPath(R67Constants.MOD_ID, "wang_pei"));

    /** owner UUID -> 领域。每个玩家同一时间至多一个领域。 */
    private final Map<UUID, DomainState> active = new HashMap<>();

    /** owner UUID -> 该领域捕获（冻结）的实体 UUID 集合。 */
    private final Map<UUID, Set<UUID>> capturedByOwner = new HashMap<>();

    /** 实体 UUID -> 冻结前的 NoAi 原值（仅 Mob 记录；多领域重叠捕获时保留最原始值）。 */
    private final Map<UUID, Boolean> noAiBackup = new HashMap<>();

    /** owner UUID -> 冷却截止的全局 gameTime（统一存于 overworld 的 manager）。 */
    private final Map<UUID, Long> cooldownUntil = new HashMap<>();

    /** 快速关闭：owner -> 关闭截止 tick。期间每 tick 削减 endTick，3 秒内把完整度压到 0。 */
    private final Map<UUID, Long> fastCloseUntil = new HashMap<>();
    /** 快速收领域的完整度下降倍率：30 倍速，(1200 tick 的领域约 2 秒收完)。 */
    public static final int FAST_CLOSE_SPEED = 30;

    /** 实体 UUID -> 该实体对应的餐桌实体 UUID（不持久化，读档后按捕获重建）。 */
    private final Map<UUID, UUID> entityToTable = new HashMap<>();

    /** 实体 UUID -> 捕获时的朝向（度）。坐姿面向由此固定；不持久化，读档后取实体自身朝向。 */
    private final Map<UUID, Float> seatYaw = new HashMap<>();

    /** 实体 UUID -> 进食进度。 */
    private final Map<UUID, EatState> eatStates = new HashMap<>();

    /** owner UUID -> 已完整吃完、存活并免疫该领域的实体 UUID（玩家）。 */
    private final Map<UUID, Set<UUID>> releasedByOwner = new HashMap<>();

    /** owner UUID -> 上次血量检测的比例（#3）。 */
    private final Map<UUID, Float> lastHealthFrac = new HashMap<>();

    /** owner UUID -> 上次血量检测的 gameTime（#3）。 */
    private final Map<UUID, Long> lastHealthCheckTick = new HashMap<>();

    /** owner UUID -> 该封闭领域生成的结界方块坐标。 */
    private final Map<UUID, List<BlockPos>> barrierByOwner = new HashMap<>();

    /** owner UUID -> 结界初始总数，用于按完整度计算应保留数量。 */
    private final Map<UUID, Integer> barrierTotals = new HashMap<>();
    /** 待渐建的结界坐标（展开时计算，按建立窗口逐步放置）。 */
    private final Map<UUID, List<BlockPos>> barrierPending = new HashMap<>();


    /** #23 合并结界组：groupId -> 组状态。 */
    private final Map<UUID, GroupState> groups = new HashMap<>();
    /** #23 owner UUID -> 所属合并组 ID。 */
    private final Map<UUID, UUID> groupByOwner = new HashMap<>();

    /** 正在执行强秒杀的实体，用于放行其伤害事件（含 wang_pei 与 kill 兜底）。 */
    private final Set<UUID> forceKilling = new HashSet<>();

    /** 存档载入后是否需要为可解析的 Mob 重设 NoAi(true)。 */
    private boolean freezeRestorePending;

    /**
     * #23 合并结界组状态。
     *
     * <p>组内各成员仍保留各自的 {@link DomainState}（规则/捕获/血量检测互不干扰），
     * 但结界外壳由组统一维护：{@link #cx}/{@link #cy}/{@link #cz} 为成员展开位置平均，
     * {@link #radius} 覆盖全部成员球体。壳维持到所有成员领域溃败，
     * 个别成员溃败只从 {@link #members} 移除，不拆除合并壳。
     */
    private static final class GroupState {
        private final UUID id;
        private final String dimension;
        private final Set<UUID> members = new HashSet<>();
        private double cx;
        private double cy;
        private double cz;
        private int radius;
        /** 合并壳开始渐建的 gameTime。 */
        private long startTick;
        /** 组内最晚结束成员的 endTick；组壳在其最后 5s 崩溃。 */
        private long endTick;
        /** 当前优势者（组内血量比例最高者），每 tick 刷新。 */
        private UUID dominant;
        /** 已放置的合并壳方块。 */
        private List<BlockPos> barrier = new ArrayList<>();
        /** 待渐建的合并壳方块。 */
        private List<BlockPos> barrierPending = new ArrayList<>();
        /** 合并壳初始总数，用于按完整度计算应保留数量。 */
        private int barrierTotal;

        private GroupState(UUID id, String dimension) {
            this.id = id;
            this.dimension = dimension;
        }

        private boolean isInside(double x, double y, double z) {
            double dx = x - cx;
            double dy = y - cy;
            double dz = z - cz;
            return dx * dx + dy * dy + dz * dz <= (double) radius * radius;
        }
    }

    public DomainManager() {
    }

    /** 取（或创建）该维度对应的领域数据。 */
    public static DomainManager get(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(
                new SavedData.Factory<>(DomainManager::new, DomainManager::load, null),
                DATA_NAME);
    }

    /** 供 DomainClash 汇总：当前活跃领域 owner 快照。 */
    public java.util.Set<UUID> activeOwners() {
        return new java.util.HashSet<>(active.keySet());
    }

    /** 供 DomainClash：该 owner 领域的对抗快照（完整度 = 剩余时间比例）。 */
    public com.restaurant67.neoforge.DomainClash.Snapshot snapshot(ServerLevel level, UUID owner) {
        DomainState s = active.get(owner);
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

    /** Fix A：跨维度判定该 owner 是否已有活跃领域（每玩家全局至多 1 个领域）。 */
    public static boolean hasActiveGlobal(MinecraftServer server, UUID owner) {
        for (ServerLevel level : server.getAllLevels()) {
            if (get(level).hasActive(owner)) {
                return true;
            }
        }
        return false;
    }

    /**
     * 展开领域。返回 false 表示已有活跃领域（任意维度）或本维度达到数量上限。
     *
     * @param open true=开放式（半径×2、无结界）；false=封闭式（原半径、生成结界壳）
     */
    public boolean deploy(ServerPlayer owner, ServerLevel level, boolean open) {
        UUID ownerId = owner.getUUID();
        MinecraftServer server = level.getServer();

        // Fix A：全局唯一性兜底，任意维度已有领域都拒绝
        if (hasActiveGlobal(server, ownerId)) {
            return false;
        }
        if (active.size() >= R67Config.MAX_ACTIVE.get()) {
            return false;
        }

        long now = level.getGameTime();
        int radius = R67Config.RADIUS.get() * (open ? 2 : 1);
        DomainState state = new DomainState(
                ownerId,
                level.dimension().location().toString(),
                owner.getX(), owner.getY(), owner.getZ(),
                radius,
                now,
                now + R67Config.DURATION_TICKS.get(),
                open);

        active.put(ownerId, state);
        // 新领域开始：清除上一轮遗留的存活名单，并以当前血量作为检测基线
        releasedByOwner.remove(ownerId);
        lastHealthFrac.put(ownerId, healthFrac(owner));
        lastHealthCheckTick.put(ownerId, now);
        setDirty();

        // 清理同 owner 的异常残留结界（正常流程因冷却不会存在）
        clearBarrier(level, ownerId);
        announceOpen(level, state);
        // A：使用者自动喊话（以本人名义向该维度广播）
        R67Chat.sayAsPlayer(level, owner, "这里是67餐厅，你们必须吃完这些东西，不然汪警卫会配你们。");
        // 封闭领域：若与现有封闭领域球体重叠则建立/加入合并组，否则生成独立壳体。
        // 开放领域没有结界，保持原逻辑不参与合并。
        if (!open) {
            List<DomainState> overlaps = findOverlappingClosedDomains(state);
            if (overlaps.isEmpty()) {
                generateBarrier(level, state);
            } else {
                formGroup(level, state, overlaps, now);
            }
        }
        // #23：合并组内由优势者按整个合并壳立即捕获；独立领域仍按自身范围
        GroupState group = groupForOwner(ownerId);
        if (group != null) {
            DomainState ruleState = active.get(group.dominant);
            controlEntities(level, ruleState != null ? ruleState : state, group);
        } else {
            controlEntities(level, state);
        }
        // 成就：成功展开一次 67餐厅
        R67Advancements.award(owner, "domain_67");
        // 方案D：领域展开后向该维度玩家同步全量领域列表（含新领域）
        R67Network.syncDimension(level);
        return true;
    }

    /** 服务端 tick 统一驱动：到期溃散、老板消失溃散，否则持续控制范围内与已捕获实体。 */
    public void tick(MinecraftServer server, ServerLevel level) {
        // 存档恢复后首个 tick：对可解析的 Mob 重新冻结，避免载入瞬间解冻
        if (freezeRestorePending) {
            freezeRestorePending = false;
            reapplyCapturedFreeze(level);
        }

        if (active.isEmpty()) {
            // 异常残留兜底：没有活跃领域却仍有捕获记录时全部释放，避免生物永久 NoAi
            if (!capturedByOwner.isEmpty()) {
                releaseAllCaptured(level);
            }
            if (!barrierByOwner.isEmpty()) {
                clearAllBarriers(level);
            }
            // #23：没有活跃领域时不应残留合并组与合并壳
            if (!groups.isEmpty()) {
                clearAllGroups(level);
            }
            if (!eatStates.isEmpty()) {
                eatStates.clear();
                entityToTable.clear();
                seatYaw.clear();
                setDirty();
            }
            return;
        }

        // 快照遍历，避免 collapse 修改 active 导致并发修改
        List<DomainState> snapshot = new ArrayList<>(active.values());
        long now = level.getGameTime();
        // 每个组每 tick 只刷新一次优势者/截止时间/合并壳
        Set<UUID> refreshedGroups = new HashSet<>();

        for (DomainState state : snapshot) {
            if (!active.containsKey(state.owner)) {
                continue;
            }
            if (state.isExpired(now)) {
                collapse(level, state, CollapseReason.EXPIRED);
                continue;
            }
            ServerPlayer owner = server.getPlayerList().getPlayer(state.owner);
            if (owner == null || owner.isDeadOrDying()) {
                collapse(level, state, CollapseReason.OWNER_GONE);
                continue;
            }
            // #3：每 100t 检测老板血量，中等跌落缩短时长，残血立即溃散
            DomainState checked = checkOwnerHealth(level, state, owner, now);
            if (checked == null) {
                continue;
            }
            state = checked;

            // 快速关闭：3 秒内把完整度线性压到 0，然后溃散
            Long closeEnd = fastCloseUntil.get(state.owner);
            if (closeEnd != null) {
                if (now >= closeEnd) {
                    fastCloseUntil.remove(state.owner);
                    collapse(level, state, CollapseReason.MANUAL);
                    continue;
                }
                long remain = state.endTick - now;
                long steps = Math.max(1L, closeEnd - now);
                long cut = Math.max(1L, remain / steps);
                long newEnd = now + Math.max(0L, remain - cut);
                DomainState closing = new DomainState(state.owner, state.dimension,
                        state.cx, state.cy, state.cz, state.radius,
                        state.startTick, newEnd, state.open);
                active.put(state.owner, closing);
                state = closing;
                // 客户端结界按 endTick 渲染，每 5 tick 同步一次让它跟着收缩
                if (now % 5L == 0L) {
                    R67Network.syncDimension(level);
                }
            }

            GroupState group = groupForOwner(state.owner);
            if (group != null) {
                if (refreshedGroups.add(group.id)) {
                    // 先刷新组元数据（优势者/截止时间/存活名单/餐桌归属），再维护合并壳
                    refreshGroup(level, group);
                    updateGroupBarrier(level, group);
                }
                // 个别成员溃散后组壳仍保留；该成员若已不在组内则本 tick 不再处理
                if (!group.members.contains(state.owner) || !active.containsKey(state.owner)) {
                    continue;
                }
            } else {
                // 独立领域保持原逻辑：完整度消散
                updateBarrier(level, state);
            }

            // 优势者必中：组内只有优势者的进食/秒杀规则生效；非优势者规则弱化
            boolean dominantRule = group == null || state.owner.equals(group.dominant);
            // 领域对撞：被更强的领域压制、或与对等领域互相抵消时，本领域的必中（进食判定与处决）失效
            if (dominantRule && !DomainClash.isSureHitActive(level, state.owner)) {
                dominantRule = false;
            }
            // 半径扫描纳入新进入的实体，随后对全部已捕获实体持续压制
            if (group == null) {
                controlEntities(level, state);
            } else if (dominantRule) {
                // 优势者规则作用于整个合并壳，而不只是自己的原始球体
                controlEntities(level, state, group);
            }
            enforceCaptured(level, state, dominantRule, group);
        }
    }

    /**
     * #3 血量维持：每 100t 检测一次老板血量比例。
     *
     * <ul>
     *   <li>中等跌落（drop &gt; 0.25 且未残血）→ 领域 endTick 减少 200t；</li>
     *   <li>残血（healthFrac &lt;= 0.2）→ 无法维持，立即 collapse；</li>
     *   <li>检测前已回复则 drop &lt;= 0，不惩罚。</li>
     * </ul>
     *
     * @return 检测后的领域状态；null 表示已溃散
     */
    private DomainState checkOwnerHealth(ServerLevel level, DomainState state,
                                         ServerPlayer owner, long now) {
        Long lastCheck = lastHealthCheckTick.get(state.owner);
        if (lastCheck != null && now - lastCheck < HEALTH_CHECK_INTERVAL) {
            return state;
        }
        lastHealthCheckTick.put(state.owner, now);
        float frac = healthFrac(owner);
        Float previous = lastHealthFrac.put(state.owner, frac);
        setDirty();

        // 残血：无论此前比例如何，一旦检测到立即溃散
        if (frac <= HEALTH_COLLAPSE_THRESHOLD) {
            collapse(level, state, CollapseReason.OWNER_WEAK);
            return null;
        }
        if (previous == null) {
            return state;
        }
        float drop = previous - frac;
        if (drop > HEALTH_DROP_THRESHOLD) {
            // 领域稳定性受损：提前结束风险，至少保留 1 秒
            long newEnd = Math.max(now + 20L, state.endTick - HEALTH_DROP_PENALTY_TICKS);
            DomainState shortened = new DomainState(
                    state.owner, state.dimension, state.cx, state.cy, state.cz,
                    state.radius, state.startTick, newEnd, state.open);
            active.put(state.owner, shortened);
            setDirty();
            // 客户端按 endTick 渲染结界，需立即同步新截止时间
            R67Network.syncDimension(level);
            owner.displayClientMessage(
                    Component.translatable("message.restaurant67.health_unstable"), true);
            return shortened;
        }
        return state;
    }

    /** 老板当前血量比例；上限非法时按 0 处理。 */
    private static float healthFrac(ServerPlayer owner) {
        float max = owner.getMaxHealth();
        if (max <= 0.0F) {
            return 0.0F;
        }
        return Math.min(1.0F, owner.getHealth() / max);
    }

    /** 领域溃散：还原捕获实体、清理餐桌/结界、移除数据、播放音效、写入持久化冷却并提示原因。 */
    private void collapse(ServerLevel level, DomainState state, CollapseReason reason) {
        // 必须清掉快速关闭标记：否则下次展开时 tick 会读到旧时间戳，
        // 判定「早就过了关闭终点」，领域刚展开就被立刻收掉。
        fastCloseUntil.remove(state.owner);
        if (active.remove(state.owner) == null) {
            return;
        }
        setDirty();

        // #23：先退出合并组。组内仍有其他成员时保留合并壳，仅移除本成员的规则贡献。
        boolean mergedGroupRemains = removeFromGroup(level, state.owner);

        // 先清理该领域的结界与捕获生物（EXPIRED 与 OWNER_GONE 溃散同样处理）
        clearBarrier(level, state.owner);
        releaseCaptured(level, state.owner);
        releasedByOwner.remove(state.owner);
        lastHealthFrac.remove(state.owner);
        lastHealthCheckTick.remove(state.owner);

        // Fix D：冷却写入 overworld 的 manager，跨维度与退出重连均有效
        MinecraftServer server = level.getServer();
        ServerLevel overworld = server.overworld();
        long now = overworld.getGameTime();
        DomainManager overworldManager = get(overworld);
        overworldManager.cooldownUntil.put(state.owner, now + R67Config.COOLDOWN_TICKS.get());
        overworldManager.setDirty();

        // 合并组仍存续时领域没有关闭：跳过打烊音效与提示，避免误报
        if (!mergedGroupRemains) {
            for (ServerPlayer player : level.players()) {
                if (!state.isInside(player.getX(), player.getY(), player.getZ())) {
                    continue;
                }
                player.playNotifySound(R67Sounds.DOMAIN_CLOSE.get(), SoundSource.PLAYERS, 1.0F, 1.0F);
                // 老板使用具体原因提示，其余在场玩家使用通用打烊提示
                if (!player.getUUID().equals(state.owner)) {
                    player.displayClientMessage(
                            Component.translatable("message.restaurant67.domain_closed"), true);
                }
            }
        }

        ServerPlayer owner = server.getPlayerList().getPlayer(state.owner);
        if (owner != null) {
            // vanilla 冷却仅用于物品栏冷却 overlay；持久化判定以 cooldownUntil 为准
            owner.getCooldowns().addCooldown(
                    R67Items.BUSINESS_LICENSE_67.get(), R67Config.COOLDOWN_TICKS.get());
            owner.displayClientMessage(Component.translatable(reason.messageKey), true);
        }
        // 方案D：溃散后广播最新领域列表，客户端据此清空结界覆层
        R67Network.syncDimension(level);
    }

    /** DEV：立即清除 owner 的持久化冷却。 */
    /**
     * 开始快速关闭领域：3 秒（60 tick）内把完整度线性压到 0 后溃散。
     *
     * <p>用于战斗结束后不想让领域继续挂着占时间——蹲下右键专属道具即触发。
     * 完整度是渐变而不是瞬间归零，录屏时能看到收缩过程。
     *
     * @return false 表示该 owner 当前没有领域
     */
    public boolean startFastClose(ServerLevel level, UUID owner) {
        if (!active.containsKey(owner)) {
            return false;
        }
        long now = level.getGameTime();
        DomainState s = active.get(owner);
        long span = Math.max(20L, (s.endTick - s.startTick) / FAST_CLOSE_SPEED);
        fastCloseUntil.put(owner, now + span);
        setDirty();
        return true;
    }

    /** 该领域是否正在快速关闭。 */
    public boolean isFastClosing(UUID owner) {
        return fastCloseUntil.containsKey(owner);
    }

    public void clearCooldown(UUID owner) {
        if (cooldownUntil.remove(owner) != null) {
            setDirty();
        }
    }

    /** Fix D：读取 owner 的持久化冷却剩余 tick（0 表示无冷却）。 */
    public static long getCooldownRemaining(MinecraftServer server, UUID owner) {
        ServerLevel overworld = server.overworld();
        DomainManager manager = get(overworld);
        Long until = manager.cooldownUntil.get(owner);
        if (until == null) {
            return 0L;
        }
        long remaining = until - overworld.getGameTime();
        if (remaining <= 0L) {
            // 顺手清理过期记录，避免 map 长期增长
            manager.cooldownUntil.remove(owner);
            manager.setDirty();
            return 0L;
        }
        return remaining;
    }

    private void announceOpen(ServerLevel level, DomainState state) {
        Component message = Component.translatable(state.open
                ? "message.restaurant67.open_domain"
                : "message.restaurant67.domain_open");
        for (ServerPlayer player : level.players()) {
            if (!state.isInside(player.getX(), player.getY(), player.getZ())) {
                continue;
            }
            player.playNotifySound(R67Sounds.DOMAIN_OPEN.get(), SoundSource.PLAYERS, 1.0F, 1.0F);
            player.displayClientMessage(message, true);
        }
    }

    /** 每 tick 扫描半径，把新进入的合格实体纳入捕获并施加控制。 */
    private void controlEntities(ServerLevel level, DomainState state) {
        controlEntities(level, state, null, state.cx, state.cy, state.cz, state.radius);
    }

    /** #23：优势者按整个合并壳的范围捕获实体，而不仅限于自己的原始球体。 */
    private void controlEntities(ServerLevel level, DomainState state, GroupState group) {
        controlEntities(level, state, group, group.cx, group.cy, group.cz, group.radius);
    }

    private void controlEntities(ServerLevel level, DomainState state, GroupState group,
                                 double cx, double cy, double cz, double r) {
        AABB area = new AABB(cx - r, cy - r, cz - r, cx + r, cy + r, cz + r);
        for (LivingEntity entity : level.getEntitiesOfClass(LivingEntity.class, area)) {
            if (!insideSphere(cx, cy, cz, r, entity.getX(), entity.getY(), entity.getZ())) {
                continue;
            }
            if (isExempt(entity, state)) {
                continue;
            }
            // 已完整吃完并免疫该领域（含合并组）的玩家不再被重新捕获
            if (isReleasedFor(group, state.owner, entity.getUUID())) {
                continue;
            }
            // 捕获新进入的实体并立即压制；已捕获实体稍后由 enforceCaptured 持续压制
            if (captureEntity(level, state, entity)) {
                enforceControl(entity, state);
            }
        }
    }

    /** 单点是否位于指定球体内（合并壳与独立领域共用）。 */
    private static boolean insideSphere(double cx, double cy, double cz, double r,
                                        double x, double y, double z) {
        double dx = x - cx;
        double dy = y - cy;
        double dz = z - cz;
        return dx * dx + dy * dy + dz * dz <= r * r;
    }

    /**
     * 将实体纳入该 owner 的捕获集；Mob 记录原 NoAi 后冻结。
     * 同时建立进食状态，可坐下者生成餐桌并摆到椅上。返回是否为本次新捕获。
     */
    private boolean captureEntity(ServerLevel level, DomainState state, LivingEntity entity) {
        UUID id = entity.getUUID();
        Set<UUID> captured = capturedByOwner.computeIfAbsent(state.owner, k -> new HashSet<>());
        if (!captured.add(id)) {
            return false;
        }
        setDirty();
        if (entity instanceof Mob mob) {
            // 多领域重叠捕获时保留最原始的原值
            noAiBackup.putIfAbsent(id, mob.isNoAi());
            mob.setNoAi(true);
        }

        // 玩家（含老板）与 Mob 都坐上餐桌；玩家不 NoAi、可自行下椅
        boolean canSit = entity instanceof Mob || entity instanceof Player;
        long now = level.getGameTime();
        // 重叠领域时不重置已有进食进度
        if (!eatStates.containsKey(id)) {
            eatStates.put(id, new EatState(0, now, now + EAT_INTERVAL_TICKS, false, canSit));
        }
        if (canSit && !entityToTable.containsKey(id)) {
            // 记录捕获瞬间的朝向，供坐姿面向锁定
            seatYaw.putIfAbsent(id, entity.getYRot());
            double scale = tableScaleFor(entity);
            spawnTable(level, id, entity, scale, entity.getYRot(), state.owner);
        }
        return true;
    }

    /** 按生物体积计算餐桌缩放：max(宽/0.6, 高/1.8)，限制在 [0.5, 6]。 */
    private static double tableScaleFor(LivingEntity entity) {
        double widthRatio = entity.getBbWidth() / TABLE_BASE_WIDTH;
        double heightRatio = entity.getBbHeight() / TABLE_BASE_HEIGHT;
        return Mth.clamp(Math.max(widthRatio, heightRatio), TABLE_SCALE_MIN, TABLE_SCALE_MAX);
    }

    /**
     * 在实体脚下生成餐桌并让实体骑乘。
     *
     * <p>餐桌锚点比实体低 0.94*scale（椅面高度），餐桌朝向 creatureYaw+180，
     * 使椅背位于生物身后、桌面伸向生物原朝向前方；生物保持 creatureYaw 面向餐桌。
     * 骑乘后由 {@link Table67Entity#positionRider} 按缩放把生物同步到椅面。
     */
    private void spawnTable(ServerLevel level, UUID entityId, LivingEntity entity,
                            double scale, float creatureYaw, UUID domainOwner) {
        EntityType<Table67Entity> type = R67EntityTypes.TABLE_67.get();
        Table67Entity table = type.create(level);
        if (table == null) {
            return;
        }
        // 餐桌原点落在地面（生物原脚部高度），椅面在其上 0.94*scale，生物抬升落座
        table.setPos(entity.getX(), entity.getY(), entity.getZ());
        table.setYRot(creatureYaw);
        table.setTableScale((float) scale);
        // 记录领域主人，供玩家右键餐桌时确认归属
        table.setDomainOwner(domainOwner);
        if (!level.addFreshEntity(table)) {
            return;
        }
        entityToTable.put(entityId, table.getUUID());
        setDirty();
        // 强制骑乘：1.21.1 渲染端 riding=isPassenger()，自动弯腿坐姿
        entity.startRiding(table, true);
    }

    /** 丢弃实体对应的餐桌。 */
    private void discardTable(ServerLevel level, UUID entityId) {
        UUID tableId = entityToTable.remove(entityId);
        if (tableId == null) {
            return;
        }
        Entity table = level.getEntity(tableId);
        if (table != null) {
            table.discard();
        }
        setDirty();
    }

    /**
     * Fix B：对已捕获实体按 UUID 持续强制压制，不受领域半径限制。
     * 被击退/位移的实体仍保持冻结；死亡/移除则清理捕获记录、餐桌与进食状态。
     * 同时驱动进食判定与 15 秒死期强秒杀。
     *
     * @param sureHit #23：是否启用进食/秒杀规则（组内仅优势者为 true，非优势者弱化为仅压制）
     * @param group   所属合并组；独立领域为 null
     */
    private void enforceCaptured(ServerLevel level, DomainState state, boolean sureHit,
                                 GroupState group) {
        Set<UUID> captured = capturedByOwner.get(state.owner);
        if (captured == null || captured.isEmpty()) {
            return;
        }
        long now = level.getGameTime();
        // 合并组内餐桌统一归属当前优势者；独立领域仍归自己
        UUID tableOwner = group != null && group.dominant != null
                ? group.dominant : state.owner;
        Iterator<UUID> iterator = captured.iterator();
        while (iterator.hasNext()) {
            UUID id = iterator.next();
            Entity entity = level.getEntity(id);
            if (entity == null) {
                // 可能位于未加载区块：保留记录，待区块加载后继续压制，溃散时统一还原
                continue;
            }
            if (!(entity instanceof LivingEntity living) || living.isRemoved() || living.isDeadOrDying()) {
                // 死亡或已移除：无需还原，直接清理捕获记录
                iterator.remove();
                removeBackupIfUnreferenced(id);
                releaseRuntimeState(level, id);
                setDirty();
                continue;
            }
            if (isExempt(living, state)) {
                // 配置变更导致转为豁免：释放并还原该实体
                iterator.remove();
                releaseEntityIfUnreferenced(level, id);
                releaseRuntimeState(level, id);
                setDirty();
                continue;
            }
            if (isReleasedFor(group, state.owner, id)) {
                // 已完整吃完并免疫该领域：移出捕获集合并还原
                iterator.remove();
                releaseEntityIfUnreferenced(level, id);
                releaseRuntimeState(level, id);
                setDirty();
                continue;
            }

            EatState eatState = eatStates.computeIfAbsent(id, k -> new EatState(
                    0, now, now + EAT_INTERVAL_TICKS, false,
                    living instanceof Mob || living instanceof Player));
            // 捕获时朝向；读档后首次处理时取实体自身朝向（实体旋转随存档保留）
            float seatYawAngle = seatYaw.computeIfAbsent(id, k -> living.getYRot());
            Table67Entity table = null;
            // 读档/区块重载后餐桌可能丢失（不持久化），按捕获实体重建并重新骑乘
            if (eatState.canSit) {
                UUID tableId = entityToTable.get(id);
                Entity existing = tableId == null ? null : level.getEntity(tableId);
                if (existing instanceof Table67Entity tableEntity && !tableEntity.isRemoved()) {
                    table = tableEntity;
                } else {
                    spawnTable(level, id, living, tableScaleFor(living), seatYawAngle, tableOwner);
                    UUID rebuiltId = entityToTable.get(id);
                    Entity rebuilt = rebuiltId == null ? null : level.getEntity(rebuiltId);
                    if (rebuilt instanceof Table67Entity rebuiltTable && !rebuiltTable.isRemoved()) {
                        table = rebuiltTable;
                    }
                }
            }

            // 进食判定；返回 true 表示已执行强秒杀，需要清理捕获记录。
            // #23：非优势者的规则弱化，仅保留压制/落座，不推进进食与死期。
            if (sureHit && enforceEating(level, state, living, eatState, now)) {
                iterator.remove();
                releaseEntityIfUnreferenced(level, id);
                releaseRuntimeState(level, id);
                setDirty();
                continue;
            }

            // 效果层与直接强制层；玩家不 NoAi、不冻结、可自由下椅与走动
            if (!(living instanceof Player)) {
                applyEffects(living);
                holdStill(living);
                // 兼容：泰坦Neo等 hurt() 读 getTarget() 无空判，保持目标非空（设为老板）避免 NPE
                if (living instanceof Mob targetMob && targetMob.getTarget() == null) {
                    ServerPlayer owner = level.getServer().getPlayerList().getPlayer(state.owner);
                    targetMob.setTarget(owner != null ? owner : targetMob);
                }
                if (living instanceof Mob mob && !mob.isNoAi()) {
                    mob.setNoAi(true);
                }
            }

            // 坐姿锚定：仅对 Mob 固定到椅面中心并面向餐桌；玩家允许主动下椅
            if (table != null && !(living instanceof Player)) {
                if (living.getVehicle() != table) {
                    living.startRiding(table, true);
                }
                // 服务端按类型级学习结果（客户端上报）选择坐姿/普通落座系数
                double seatFactor = Table67Entity.seatFactorFor(
                        SitLearning.serverSeatFactor(living));
                living.setPos(table.getX(),
                        table.getY() + seatFactor * table.getTableScale(),
                        table.getZ());
                float faceYaw = seatYawAngle; // 面向餐桌（实测再转180°后正对桌面）
                living.setYRot(faceYaw);
                living.setYBodyRot(faceYaw);
                living.setYHeadRot(faceYaw);
            }
        }
        if (captured.isEmpty()) {
            capturedByOwner.remove(state.owner);
        }
    }

    /**
     * 单实体进食判定。
     *
     * <p>Mob 保持每 5 秒自动判定；玩家不自动进食，改由右键餐桌触发（见
     * {@link #tryPlayerEat}）。15 秒死期与进食失败在必中被中和时跳过并重置死期。
     *
     * @return true 表示已触发 15 秒死期强秒杀
     */
    private boolean enforceEating(ServerLevel level, DomainState state, LivingEntity entity,
                                  EatState eatState, long now) {
        // 15 秒死期：以最近一次成功进食为准；被中和时不累计死期
        if (now - eatState.lastEatTick >= STARVE_TICKS) {
            if (SureHitNeutralizer.isNeutralized(level, entity)) {
                // 必中被抵消：重置死期计时，等中和结束后重新计算
                eatState.lastEatTick = now;
                setDirty();
            } else {
                forceKill(level, entity);
                return true;
            }
        }

        // 玩家：不自动判定，等待主动右键餐桌
        if (entity instanceof Player) {
            return false;
        }

        // 每 5 秒判定一次；失败后停止进食，等待死期
        // 玩家只在主动右键餐桌时判定（见 tryPlayerEat），不参与自动进食轮询
        if (entity instanceof Player) {
            return false;
        }
        // 玩家只在主动右键餐桌时判定（见 tryPlayerEat），不参与自动进食轮询
        if (entity instanceof Player) {
            return false;
        }
        if (eatState.canSit && !eatState.failed && now >= eatState.nextEatTick) {
            eatState.nextEatTick = now + EAT_INTERVAL_TICKS;
            double probability = EAT_FAIL_BASE * (eatState.level + 1);
            if (level.random.nextDouble() < probability) {
                if (SureHitNeutralizer.isNeutralized(level, entity)) {
                    // 必中被中和：跳过本次失败，不置 failed，也不累计死期
                    eatState.lastEatTick = now;
                } else {
                    eatState.failed = true;
                    notifyEatFailed(level, state, entity);
                }
            } else {
                eatState.level++;
                eatState.lastEatTick = now;
                // 进石等级 amplifier = level - 1，每次成功刷新
                entity.addEffect(new MobEffectInstance(R67Effects.JINSHI_67,
                        JINSHI_DURATION, eatState.level - 1, false, true, true));
            }
            setDirty();
        }
        return false;
    }

    /** 进食失败：仅提示老板、点名失败生物、走聊天栏，避免刷屏与指向错误。 */
    private void notifyEatFailed(ServerLevel level, DomainState state, LivingEntity entity) {
        ServerPlayer owner = level.getServer().getPlayerList().getPlayer(state.owner);
        if (owner != null) {
            owner.displayClientMessage(
                    Component.translatable("message.restaurant67.eat_failed_named", entity.getDisplayName()), false);
        }
    }

    /**
     * 玩家主动右键餐桌进行一次进食判定（#other）。
     *
     * <p>成功累加，达到 {@link #PLAYER_MEAL_SUCCESSES} 次即完整吃完、存活并免疫该领域；
     * 失败不锁死进食（玩家可继续点击），但 15 秒死期仍以上次成功时间为准。
     * 玩家可随时下椅，再次右键餐桌会重新落座。
     *
     * @return true 表示本次交互已被餐桌消费
     */
    public boolean tryPlayerEat(ServerPlayer player, Table67Entity table) {
        UUID ownerId = table.getDomainOwner();
        if (ownerId == null || !(table.level() instanceof ServerLevel level)) {
            return false;
        }
        UUID playerId = player.getUUID();
        DomainState state = active.get(ownerId);
        GroupState group = groupForOwner(ownerId);
        if (state == null) {
            // 餐桌记录的主人可能已溃散/合并组换主：按“仍捕获该玩家的合并组”兜底
            GroupState capturingGroup = findCapturingGroup(playerId);
            if (capturingGroup != null) {
                group = capturingGroup;
                UUID groupOwner = preferredGroupOwner(capturingGroup);
                DomainState groupState = groupOwner == null ? null : active.get(groupOwner);
                if (groupState != null) {
                    state = groupState;
                    ownerId = groupOwner;
                }
            }
        }
        if (state == null) {
            return false;
        }
        if (group == null) {
            group = groupForOwner(state.owner);
        }
        // #23：合并组内进食规则按优势者领域生效
        UUID ruleOwner = group != null && group.dominant != null ? group.dominant : state.owner;
        DomainState ruleState = active.getOrDefault(ruleOwner, state);
        if (!isCapturedFor(group, ruleOwner, playerId)
                || isReleasedFor(group, ruleOwner, playerId)) {
            return false;
        }
        EatState eatState = eatStates.get(playerId);
        if (eatState == null || !eatState.canSit || eatState.failed) {
            return false;
        }

        long now = level.getGameTime();
        // 主动点击餐桌视为重新落座；之后仍可潜行下椅
        if (player.getVehicle() != table) {
            player.startRiding(table, true);
        }
        // 同步餐桌归属当前优势者，后续交互直接按组规则解析
        table.setDomainOwner(ruleOwner);

        // 玩家失败概率显著高于其他实体，且随已吃口数递增（越吃越吃不下）
        double probability = PLAYER_EAT_FAIL_BASE * (eatState.level + 1);
        if (level.random.nextDouble() < probability) {
            // 失败不锁死：玩家可以继续吃，但失败概率照常累积；死期只认上次成功
            player.displayClientMessage(
                    Component.translatable("message.restaurant67.player_bite_failed"), true);
            notifyEatFailed(level, ruleState, player);
        } else {
            eatState.level++;
            eatState.lastEatTick = now;
            player.addEffect(new MobEffectInstance(R67Effects.JINSHI_67,
                    JINSHI_DURATION, eatState.level - 1, false, true, true));
            // 不再有「吃够次数即免疫」：必须持续进食直到领域结束，否则 15 秒死期照杀
            player.displayClientMessage(Component.translatable(
                    "message.restaurant67.player_bite_success", eatState.level), true);
        }
        setDirty();
        return true;
    }

    /** #23：查找仍捕获该实体的合并组（餐桌归属过期时兜底）。 */
    private GroupState findCapturingGroup(UUID entityId) {
        for (GroupState group : groups.values()) {
            for (UUID member : group.members) {
                Set<UUID> captured = capturedByOwner.get(member);
                if (captured != null && captured.contains(entityId)) {
                    return group;
                }
            }
        }
        return null;
    }

    /** 组内该实体是否被任一成员捕获。 */
    private boolean isCapturedFor(GroupState group, UUID owner, UUID entityId) {
        Set<UUID> direct = capturedByOwner.get(owner);
        if (direct != null && direct.contains(entityId)) {
            return true;
        }
        if (group == null) {
            return false;
        }
        for (UUID member : group.members) {
            Set<UUID> captured = capturedByOwner.get(member);
            if (captured != null && captured.contains(entityId)) {
                return true;
            }
        }
        return false;
    }

    /** 玩家完整吃完：移出捕获集合并记入该领域的存活名单，永久免疫该领域（含合并组）。 */
    private void releasePlayer(ServerLevel level, DomainState state, ServerPlayer player) {
        UUID playerId = player.getUUID();
        GroupState group = groupForOwner(state.owner);
        if (group != null) {
            // 合并组：从所有成员的捕获集中移除，存活名单记在优势者名下（组内共享检查）
            for (UUID member : new ArrayList<>(group.members)) {
                Set<UUID> captured = capturedByOwner.get(member);
                if (captured == null) {
                    continue;
                }
                captured.remove(playerId);
                if (captured.isEmpty()) {
                    capturedByOwner.remove(member);
                }
            }
        } else {
            Set<UUID> captured = capturedByOwner.get(state.owner);
            if (captured != null) {
                captured.remove(playerId);
                if (captured.isEmpty()) {
                    capturedByOwner.remove(state.owner);
                }
            }
        }
        releasedByOwner.computeIfAbsent(state.owner, k -> new HashSet<>()).add(playerId);
        releaseEntityIfUnreferenced(level, playerId);
        releaseRuntimeState(level, playerId);
        setDirty();

        player.displayClientMessage(
                Component.translatable("message.restaurant67.meal_complete"), true);
        ServerPlayer owner = level.getServer().getPlayerList().getPlayer(state.owner);
        if (owner != null && !owner.getUUID().equals(playerId)) {
            owner.displayClientMessage(
                    Component.translatable("message.restaurant67.customer_survived",
                            player.getDisplayName()), false);
        }
    }

    /** 该实体是否已完整吃完并免疫该 owner 的领域。 */
    private boolean isReleased(UUID owner, UUID entityId) {
        Set<UUID> released = releasedByOwner.get(owner);
        return released != null && released.contains(entityId);
    }

    /** #23：合并组内任一成员的存活名单都视为该组免疫（优势者切换后仍有效）。 */
    private boolean isReleasedFor(GroupState group, UUID owner, UUID entityId) {
        // 需求变更（2026-11-29）：取消「吃够次数即免疫领域」，
        // 玩家必须持续进食；旧存档的存活名单一律不再生效。
        if (true) {
            return false;
        }
        if (isReleased(owner, entityId)) {
            return true;
        }
        if (group == null) {
            return false;
        }
        for (UUID member : group.members) {
            if (isReleased(member, entityId)) {
                return true;
            }
        }
        return false;
    }

    /** 强秒杀：wang_pei 已带 bypass 标签；若仍存活则 kill() 兜底。 */
    private void forceKill(ServerLevel level, LivingEntity entity) {
        // 强秒杀前先下座，避免伤害/死亡流程与骑乘状态相互干扰
        entity.stopRiding();
        forceKilling.add(entity.getUUID());
        try {
            entity.hurt(wangPei(level), Float.MAX_VALUE);
            if (!entity.isDeadOrDying() && !entity.isRemoved()) {
                entity.kill();
            }
        } finally {
            forceKilling.remove(entity.getUUID());
        }
    }

    /** 构造 restaurant67:wang_pei 伤害源。 */
    private static DamageSource wangPei(ServerLevel level) {
        return new DamageSource(level.registryAccess()
                .registryOrThrow(Registries.DAMAGE_TYPE)
                .getHolderOrThrow(WANG_PEI));
    }

    /** 豁免判定：老板、玩家（默认）、免疫标签、白名单模式之外。 */
    private static boolean isExempt(LivingEntity entity, DomainState state) {
        if (entity.isDeadOrDying() || entity.isSpectator()) {
            return true;
        }
        if (R67Config.OWNER_IMMUNE.get() && entity.getUUID().equals(state.owner)) {
            return true;
        }
        if (entity instanceof Player && !R67Config.AFFECT_PLAYERS.get()) {
            return true;
        }
        if (entity.getType().is(TAG_IMMUNE)) {
            return true;
        }
        return R67Config.USE_TAG_WHITELIST.get() && !entity.getType().is(TAG_CONTROLLABLE);
    }

    /**
     * 通用控制单个生物。不依赖任何模组 API。
     */
    public static void enforceControl(LivingEntity entity, DomainState state) {
        if (isExempt(entity, state)) {
            return;
        }
        // 玩家（含老板）不施加定身/效果层，保留自由行动与下椅能力
        if (entity instanceof Player) {
            return;
        }
        applyEffects(entity);
        holdStill(entity);
    }

    private static void applyEffects(LivingEntity entity) {
        // 自家 diner 始终刷新，保证控制效果不中断
        entity.addEffect(new MobEffectInstance(
                R67Effects.DINER_67, EFFECT_DURATION, 0, false, false, true));
        // 虚弱/发光仅在缺失或临近结束时补，避免覆盖外部长时长效果
        applyEffectIfMissingOrExpiring(entity, MobEffects.WEAKNESS, 4);
        applyEffectIfMissingOrExpiring(entity, MobEffects.GLOWING, 0);
    }

    private static void applyEffectIfMissingOrExpiring(LivingEntity entity, Holder<MobEffect> effect, int amplifier) {
        MobEffectInstance current = entity.getEffect(effect);
        if (current == null || current.getDuration() < EFFECT_REFRESH_THRESHOLD) {
            entity.addEffect(new MobEffectInstance(
                    effect, EFFECT_DURATION, amplifier, false, false, true));
        }
    }

    /** 直接强制层：清目标、停寻路、清零速度、取消攻击性。 */
    private static void holdStill(LivingEntity entity) {
        if (entity instanceof Mob mob) {
            // 不强制清目标：泰坦Neo等模组 hurt() 直接读 getTarget() 无空判，清目标会致其 NPE；
            // 定身/禁武已由 NoAi + 攻击事件拦截保证。
            mob.getNavigation().stop();
            mob.setDeltaMovement(Vec3.ZERO);
            mob.setAggressive(false);
        } else {
            // 非 Mob 的 LivingEntity（如盔甲架）没有寻路/目标，直接每 tick 清零速度定身
            entity.setDeltaMovement(Vec3.ZERO);
        }
    }

    /** 领域溃散时释放该 owner 捕获的全部实体并还原 NoAi/效果。 */
    private void releaseCaptured(ServerLevel level, UUID owner) {
        Set<UUID> captured = capturedByOwner.remove(owner);
        if (captured == null || captured.isEmpty()) {
            return;
        }
        for (UUID id : captured) {
            releaseEntityIfUnreferenced(level, id);
            releaseRuntimeState(level, id);
        }
        setDirty();
    }

    /** 无活跃领域时释放全部残留捕获（异常数据兜底）。 */
    private void releaseAllCaptured(ServerLevel level) {
        for (Set<UUID> ids : capturedByOwner.values()) {
            for (UUID id : ids) {
                Entity entity = level.getEntity(id);
                if (entity != null) {
                    // 异常兜底同样先下座，再丢弃餐桌
                    entity.stopRiding();
                }
                if (entity instanceof LivingEntity living && !living.isRemoved()) {
                    restoreEntity(living, id);
                }
                discardTable(level, id);
            }
        }
        capturedByOwner.clear();
        noAiBackup.clear();
        entityToTable.clear();
        eatStates.clear();
        seatYaw.clear();
        releasedByOwner.clear();
        lastHealthFrac.clear();
        lastHealthCheckTick.clear();
        setDirty();
    }

    /** 若没有其它领域仍捕获该实体，则还原并移除 NoAi 备份。 */
    private void releaseEntityIfUnreferenced(ServerLevel level, UUID id) {
        if (isCapturedByAnyOwner(id)) {
            return;
        }
        Entity entity = level.getEntity(id);
        if (entity instanceof LivingEntity living && !living.isRemoved()) {
            restoreEntity(living, id);
        }
        noAiBackup.remove(id);
    }

    /** 若没有其它领域仍捕获该实体，则清理其餐桌与进食状态。 */
    private void releaseRuntimeState(ServerLevel level, UUID id) {
        if (isCapturedByAnyOwner(id)) {
            return;
        }
        // 溃散/死亡/转豁免统一路径：先下座，再丢弃餐桌
        Entity entity = level.getEntity(id);
        if (entity != null) {
            entity.stopRiding();
        }
        discardTable(level, id);
        eatStates.remove(id);
        seatYaw.remove(id);
    }

    private void removeBackupIfUnreferenced(UUID id) {
        if (!isCapturedByAnyOwner(id)) {
            noAiBackup.remove(id);
        }
    }

    private boolean isCapturedByAnyOwner(UUID id) {
        for (Set<UUID> ids : capturedByOwner.values()) {
            if (ids.contains(id)) {
                return true;
            }
        }
        return false;
    }

    /** 还原单个实体：恢复冻结前的 NoAi 并移除本模组施加的效果。 */
    private void restoreEntity(LivingEntity entity, UUID id) {
        if (entity instanceof Mob mob) {
            mob.setNoAi(noAiBackup.getOrDefault(id, false));
        }
        entity.removeEffect(R67Effects.DINER_67);
        entity.removeEffect(R67Effects.JINSHI_67);
        // 玩家未被施加定身效果层，避免误删玩家原有的虚弱/发光
        if (!(entity instanceof Player)) {
            entity.removeEffect(MobEffects.WEAKNESS);
            entity.removeEffect(MobEffects.GLOWING);
        }
    }

    /** 存档载入后对可解析的已捕获 Mob 重新冻结。 */
    private void reapplyCapturedFreeze(ServerLevel level) {
        for (Set<UUID> ids : capturedByOwner.values()) {
            for (UUID id : ids) {
                Entity entity = level.getEntity(id);
                if (entity instanceof Mob mob && !mob.isRemoved()) {
                    mob.setNoAi(true);
                }
            }
        }
    }

    /** 目标改变兜底：领域内生物不允许锁定任何目标。 */
    @SubscribeEvent
    public static void onChangeTarget(LivingChangeTargetEvent event) {
        // 不置空目标（兼容泰坦Neo等无空判模组）；禁武由 NoAi + 攻击事件拦截保证。
    }

    /** Fix C：攻击兜底：攻击者或受害者任一方在领域内都取消（餐厅内不得施暴也不得被打）。 */
    @SubscribeEvent
    public static void onIncomingDamage(LivingIncomingDamageEvent event) {
        // 强秒杀伤害（wang_pei 及 kill 兜底）必须放行，否则会被本领域自身拦下
        if (event.getSource().is(WANG_PEI) || isForceKilling(event.getEntity())) {
            return;
        }
        // 领域规则「禁止动武」属于必中：简单领域/落花之情能中和，领域对撞也能把它抵消
        Entity attacker = event.getSource().getEntity();
        if (ruleNeutralized(event.getEntity()) || ruleNeutralized(attacker)) {
            return;
        }
        if (ruleOverriddenByClash(event.getEntity()) || ruleOverriddenByClash(attacker)) {
            return;
        }
        if (isInsideActiveDomain(event.getEntity())) {
            event.setCanceled(true);
            return;
        }
        if (attacker instanceof LivingEntity living && isInsideActiveDomain(living)) {
            event.setCanceled(true);
        }
    }

    /**
     * 该实体所处的 67餐厅 领域，是否在领域对撞中被压制或对等抵消。
     *
     * <p>是的话，这个领域的「禁止动武」规则失效——对应「术式互相抵消」。
     *
     * <p>注意：攻击者可能为 null（环境伤害、坠落、火焰等无来源伤害），
     * 所以必须先判 null 再碰 level()。
     */
    private static boolean ruleOverriddenByClash(Entity entity) {
        if (entity == null || !(entity.level() instanceof ServerLevel level)) {
            return false;
        }
        UUID owner = domainOwnerAt(level, entity.getX(), entity.getY(), entity.getZ());
        return owner != null && !DomainClash.isSureHitActive(level, owner);
    }

    /**
     * 领域规则本身是否被中和。
     *
     * <p>餐厅里的「禁止动武」和进食判定一样是必中效果，因此简易领域（圆内全额中和）与
     * 落花之情（概率减免）都能让这条规则失效——放开攻击的一方可以动手，
     * 同时他自己也不再享受「不得被打」的保护。
     */
    private static boolean ruleNeutralized(Entity entity) {
        if (!(entity instanceof LivingEntity living) || !(living.level() instanceof ServerLevel level)) {
            return false;
        }
        return SureHitNeutralizer.isNeutralized(level, living);
    }

    /** Fix C：伤害兜底：攻击者或受害者任一方在领域内都将伤害归零。 */
    @SubscribeEvent
    public static void onLivingDamage(LivingDamageEvent.Pre event) {
        if (event.getSource().is(WANG_PEI) || isForceKilling(event.getEntity())) {
            return;
        }
        // PVP 场景：任一方中和了领域规则时，伤害照常结算（环境伤害仍然归零）
        Entity hurtAttacker = event.getSource().getEntity();
        if (hurtAttacker != null
                && (ruleNeutralized(event.getEntity()) || ruleNeutralized(hurtAttacker))) {
            return;
        }
        if (ruleOverriddenByClash(event.getEntity()) || ruleOverriddenByClash(hurtAttacker)) {
            return;
        }
        if (isInsideActiveDomain(event.getEntity())) {
            event.setNewDamage(0.0F);
            return;
        }
        Entity attacker = event.getSource().getEntity();
        if (attacker instanceof LivingEntity living && isInsideActiveDomain(living)) {
            event.setNewDamage(0.0F);
        }
    }

    /** 该实体是否正处于强秒杀流程中。 */
    private static boolean isForceKilling(LivingEntity entity) {
        if (!(entity.level() instanceof ServerLevel level)) {
            return false;
        }
        return get(level).forceKilling.contains(entity.getUUID());
    }

    /** 服务端每 tick 末尾统一驱动所有维度。 */
    public static void tickAll(MinecraftServer server) {
        // 每 20 tick 把自己的领域完整度推到行动栏
        if (server != null && server.getTickCount() % 20 == 0) {
            DomainClash.pushHud(server);
        }
        if (!server.isRunning()) {
            return;
        }
        // 简易领域独立驱动，即使当前没有任何常规领域也要衰减/同步
        SimpleDomainManager.tickAll(server);
        for (ServerLevel level : server.getAllLevels()) {
            DomainManager manager = get(level);
            // Fix E：无领域、无捕获、无结界残留、无合并组时跳过，降低空转开销
            if (manager.active.isEmpty() && manager.capturedByOwner.isEmpty()
                    && manager.barrierByOwner.isEmpty() && manager.groups.isEmpty()) {
                continue;
            }
            manager.tick(server, level);
        }
    }

    /** 服务端每 tick 末尾统一驱动。 */
    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        tickAll(event.getServer());
    }

    private static boolean isInsideActiveDomain(LivingEntity entity) {
        if (!(entity.level() instanceof ServerLevel level)) {
            return false;
        }
        DomainManager manager = get(level);
        // Fix E：空领域短路，避免无谓遍历
        if (manager.active.isEmpty() && manager.groups.isEmpty()) {
            return false;
        }
        return manager.containsInside(entity.getX(), entity.getY(), entity.getZ());
    }

    /**
     * 返回覆盖该点的 67餐厅 领域持有者；不覆盖返回 null。
     *
     * <p>用于把「领域规则」和领域对撞结果挂钩：规则属于某个领域，
     * 该领域被压制或对等抵消时，规则本身也该失效。
     */
    public static UUID domainOwnerAt(ServerLevel level, double x, double y, double z) {
        DomainManager manager = get(level);
        if (manager.active.isEmpty() && manager.groups.isEmpty()) {
            return null;
        }
        // 合并壳范围通常大于单个成员球体，优先按组判定
        for (GroupState group : manager.groups.values()) {
            if (group.isInside(x, y, z)) {
                return group.dominant;
            }
        }
        for (DomainState state : manager.active.values()) {
            if (state.isInside(x, y, z)) {
                return state.owner;
            }
        }
        return null;
    }

    private boolean containsInside(double x, double y, double z) {
        // Fix E：空领域短路
        if (active.isEmpty() && groups.isEmpty()) {
            return false;
        }
        // #23：合并壳覆盖范围通常大于任何单个成员球体，需优先按组判定
        for (GroupState group : groups.values()) {
            if (group.isInside(x, y, z)) {
                return true;
            }
        }
        for (DomainState state : active.values()) {
            if (state.isInside(x, y, z)) {
                return true;
            }
        }
        return false;
    }

    /**
     * 方案D：服务器封禁判定——该维度任一活跃领域球形包含该方块（按方块中心）。
     * 仅用于事件拦截，不修改任何方块状态。
     */
    public boolean isSealed(ServerLevel level, BlockPos pos) {
        return isInsideAnyDomain(pos.getX() + 0.5D, pos.getY() + 0.5D, pos.getZ() + 0.5D);
    }

    /** 坐标是否位于该维度任一活跃领域内（传送/跨维度拦截用）。 */
    public boolean isInsideAnyDomain(double x, double y, double z) {
        return containsInside(x, y, z);
    }

    /** 坐标是否位于 owner 之外的任一活跃领域内（简易领域快速衰减判定用）。 */
    public boolean isInsideOtherDomain(UUID owner, double x, double y, double z) {
        GroupState ownGroup = groupForOwner(owner);
        // #23：合并组内其他成员的领域属于同一个领域，不算“他人领域”；其他组仍算
        for (GroupState group : groups.values()) {
            if (group != ownGroup && group.isInside(x, y, z)) {
                return true;
            }
        }
        for (DomainState state : active.values()) {
            if (state.owner.equals(owner)) {
                continue;
            }
            if (ownGroup != null && ownGroup.members.contains(state.owner)) {
                continue;
            }
            if (state.isInside(x, y, z)) {
                return true;
            }
        }
        return false;
    }

    /** 返回包含该方块中心的领域主人 UUID；合并壳优先返回当前优势者。 */
    public UUID findDomainOwnerAt(BlockPos pos) {
        double x = pos.getX() + 0.5D;
        double y = pos.getY() + 0.5D;
        double z = pos.getZ() + 0.5D;
        for (GroupState group : groups.values()) {
            if (group.isInside(x, y, z)) {
                return preferredGroupOwner(group);
            }
        }
        for (DomainState state : active.values()) {
            if (state.isInside(x, y, z)) {
                return state.owner;
            }
        }
        return null;
    }

    /** 返回管理列表中包含该结界方块坐标的领域主人 UUID；合并壳返回当前优势者。 */
    public UUID findBarrierOwner(BlockPos pos) {
        for (GroupState group : groups.values()) {
            if (group.barrier.contains(pos) || group.barrierPending.contains(pos)) {
                return preferredGroupOwner(group);
            }
        }
        for (Map.Entry<UUID, List<BlockPos>> entry : barrierByOwner.entrySet()) {
            if (entry.getValue().contains(pos)) {
                return entry.getKey();
            }
        }
        return null;
    }

    /**
     * #9：创造模式破坏结界方块后，从管理列表中移除该坐标并修正初始总数，
     * 避免后续完整度消散重复清理或数量错乱。
     */
    public void onBarrierBroken(ServerLevel level, BlockPos pos) {
        // #23：合并壳方块优先按组处理
        for (GroupState group : groups.values()) {
            if (!group.barrier.remove(pos) && !group.barrierPending.remove(pos)) {
                continue;
            }
            group.barrierTotal = Math.max(0, group.barrierTotal - 1);
            setDirty();
            return;
        }
        for (Map.Entry<UUID, List<BlockPos>> entry : barrierByOwner.entrySet()) {
            if (!entry.getValue().remove(pos)) {
                continue;
            }
            List<BlockPos> pending = barrierPending.get(entry.getKey());
            if (pending != null) {
                pending.remove(pos);
            }
            int total = barrierTotals.getOrDefault(entry.getKey(), entry.getValue().size() + 1);
            barrierTotals.put(entry.getKey(), Math.max(0, total - 1));
            setDirty();
            return;
        }
    }

    /** 返回 owner 所属合并组；未合并返回 null。 */
    private GroupState groupForOwner(UUID owner) {
        UUID groupId = groupByOwner.get(owner);
        return groupId == null ? null : groups.get(groupId);
    }

    /** #23：组内优先返回当前优势者；优势者离线/缺失时回退到任一活跃成员。 */
    private UUID preferredGroupOwner(GroupState group) {
        if (group.dominant != null && active.containsKey(group.dominant)) {
            return group.dominant;
        }
        for (UUID member : group.members) {
            if (active.containsKey(member)) {
                return member;
            }
        }
        if (group.dominant != null) {
            return group.dominant;
        }
        return group.members.isEmpty() ? null : group.members.iterator().next();
    }

    /** 当前活跃领域的只读快照，供网络同步汇总。 */
    public List<DomainState> activeDomains() {
        return new ArrayList<>(active.values());
    }

    // ===================== #23 合并结界 =====================

    /** 找出与新封闭领域球体重叠的全部现有封闭领域（含按合并壳判定的组成员）。 */
    private List<DomainState> findOverlappingClosedDomains(DomainState state) {
        Set<UUID> overlapOwners = new HashSet<>();
        for (DomainState other : active.values()) {
            if (other.owner.equals(state.owner) || other.open) {
                continue;
            }
            if (spheresOverlap(state.cx, state.cy, state.cz, state.radius,
                    other.cx, other.cy, other.cz, other.radius)) {
                overlapOwners.add(other.owner);
            }
        }
        // 合并组的壳通常大于成员原始球体：新领域即使只与合并壳重叠也应并入该组
        for (GroupState group : groups.values()) {
            if (spheresOverlap(state.cx, state.cy, state.cz, state.radius,
                    group.cx, group.cy, group.cz, group.radius)) {
                overlapOwners.addAll(group.members);
            }
        }
        List<DomainState> overlaps = new ArrayList<>();
        for (UUID owner : overlapOwners) {
            DomainState other = active.get(owner);
            if (other != null && !other.open) {
                overlaps.add(other);
            }
        }
        return overlaps;
    }

    /** 两个球体是否相交（球心距离 <= 半径和）。 */
    private static boolean spheresOverlap(double ax, double ay, double az, double ar,
                                          double bx, double by, double bz, double br) {
        double dx = ax - bx;
        double dy = ay - by;
        double dz = az - bz;
        double sum = ar + br;
        return dx * dx + dy * dy + dz * dz <= sum * sum;
    }

    /**
     * 建立/扩展合并组：并入新领域及所有重叠领域所属的旧组，
     * 取消各自的独立壳后重建一个覆盖全部成员球体的合并壳。
     */
    private void formGroup(ServerLevel level, DomainState state,
                           List<DomainState> overlaps, long now) {
        Set<UUID> memberIds = new HashSet<>();
        memberIds.add(state.owner);
        Set<UUID> involvedGroupIds = new HashSet<>();
        for (DomainState other : overlaps) {
            memberIds.add(other.owner);
            UUID groupId = groupByOwner.get(other.owner);
            if (groupId != null) {
                involvedGroupIds.add(groupId);
            }
        }
        // 与新领域重叠的可能是另一个组的成员：整组并入，避免组碎裂
        for (UUID groupId : involvedGroupIds) {
            GroupState old = groups.get(groupId);
            if (old != null) {
                memberIds.addAll(old.members);
            }
        }
        // 先拆除涉及的旧组与旧合并壳，并取消所有成员的独立壳
        for (UUID groupId : involvedGroupIds) {
            GroupState old = groups.get(groupId);
            if (old != null) {
                detachGroup(level, old);
            }
        }
        for (UUID member : memberIds) {
            clearBarrier(level, member);
        }

        GroupState group = new GroupState(
                UUID.randomUUID(), level.dimension().location().toString());
        group.members.addAll(memberIds);
        // 过滤已溃散/开放领域等脏数据
        group.members.removeIf(member -> {
            DomainState memberState = active.get(member);
            return memberState == null || memberState.open;
        });
        if (group.members.size() < 2) {
            // 理论不可达；若发生则回退为独立壳，保持可用性
            if (active.containsKey(state.owner)) {
                generateBarrier(level, state);
            }
            return;
        }

        recomputeGroupGeometry(group);
        group.startTick = now;
        group.endTick = maxMemberEndTick(group);
        groups.put(group.id, group);
        for (UUID member : group.members) {
            groupByOwner.put(member, group.id);
        }
        refreshGroup(level, group);
        generateGroupBarrier(level, group);
        setDirty();
    }

    /** 从 groups/groupByOwner 移除组并清空其合并壳（不触碰成员领域与捕获）。 */
    private void detachGroup(ServerLevel level, GroupState group) {
        groups.remove(group.id);
        for (UUID member : new ArrayList<>(group.members)) {
            groupByOwner.remove(member, group.id);
        }
        clearGroupBarrier(level, group);
    }

    /** 移除组并持久化脏标记。 */
    private void removeGroup(ServerLevel level, GroupState group) {
        detachGroup(level, group);
        setDirty();
    }

    /** 组成员溃败：移除成员；组空才拆壳，否则保留合并壳并维护优势者/存活名单。 */
    private boolean removeFromGroup(ServerLevel level, UUID owner) {
        UUID groupId = groupByOwner.remove(owner);
        if (groupId == null) {
            return false;
        }
        GroupState group = groups.get(groupId);
        if (group == null) {
            return false;
        }
        group.members.remove(owner);
        if (group.members.isEmpty()) {
            removeGroup(level, group);
            return false;
        }
        // 个别成员溃败不拆壳：仅移除其规则贡献，并把其存活名单转移给新优势者
        Set<UUID> released = releasedByOwner.remove(owner);
        refreshGroup(level, group);
        // 其余成员若都已失效，refreshGroup 已拆组；此时合并壳不再存续
        if (!groups.containsKey(group.id)) {
            return false;
        }
        if (released != null && !released.isEmpty() && group.dominant != null) {
            releasedByOwner.computeIfAbsent(group.dominant, k -> new HashSet<>()).addAll(released);
        }
        setDirty();
        return true;
    }

    /** 重算合并壳几何：center=成员展开位置平均，radius 覆盖全部成员球体。 */
    private void recomputeGroupGeometry(GroupState group) {
        double sx = 0.0D;
        double sy = 0.0D;
        double sz = 0.0D;
        int count = 0;
        for (UUID member : group.members) {
            DomainState state = active.get(member);
            if (state == null) {
                continue;
            }
            sx += state.cx;
            sy += state.cy;
            sz += state.cz;
            count++;
        }
        if (count == 0) {
            return;
        }
        group.cx = sx / count;
        group.cy = sy / count;
        group.cz = sz / count;
        double maxDist = 0.0D;
        for (UUID member : group.members) {
            DomainState state = active.get(member);
            if (state == null) {
                continue;
            }
            double dx = state.cx - group.cx;
            double dy = state.cy - group.cy;
            double dz = state.cz - group.cz;
            double distance = Math.sqrt(dx * dx + dy * dy + dz * dz);
            maxDist = Math.max(maxDist, distance + state.radius);
        }
        group.radius = Math.max(1, Mth.ceil(maxDist));
    }

    /** 组内最晚结束成员的 endTick；合并壳维持到最后一个成员结束。 */
    private long maxMemberEndTick(GroupState group) {
        long max = 0L;
        for (UUID member : group.members) {
            DomainState state = active.get(member);
            if (state != null) {
                max = Math.max(max, state.endTick);
            }
        }
        return max;
    }

    /** 刷新组元数据：清理失效成员、更新截止时间、重选优势者并重定向餐桌归属。 */
    private void refreshGroup(ServerLevel level, GroupState group) {
        Iterator<UUID> iterator = group.members.iterator();
        while (iterator.hasNext()) {
            UUID member = iterator.next();
            if (!active.containsKey(member)) {
                groupByOwner.remove(member, group.id);
                iterator.remove();
            }
        }
        if (group.members.isEmpty()) {
            removeGroup(level, group);
            return;
        }
        long oldEnd = group.endTick;
        group.endTick = maxMemberEndTick(group);
        UUID oldDominant = group.dominant;
        UUID dominant = resolveDominant(level, group);
        if (!Objects.equals(oldDominant, dominant)) {
            group.dominant = dominant;
            retargetGroupTables(level, group);
        }
        if (oldEnd != group.endTick) {
            setDirty();
        }
    }

    /**
     * 优势者判定：组内当前血量比例最高者。
     * 血量比例相同按更早展开者优先，再按 UUID 保证确定性。
     */
    private UUID resolveDominant(ServerLevel level, GroupState group) {
        MinecraftServer server = level.getServer();
        UUID best = null;
        float bestFrac = -1.0F;
        long bestStart = Long.MAX_VALUE;
        UUID fallback = null;
        for (UUID member : group.members) {
            DomainState state = active.get(member);
            if (state == null) {
                continue;
            }
            if (fallback == null) {
                fallback = member;
            }
            ServerPlayer player = server.getPlayerList().getPlayer(member);
            if (player == null || player.isDeadOrDying()) {
                continue;
            }
            float frac = healthFrac(player);
            boolean better = frac > bestFrac;
            if (!better && frac == bestFrac) {
                if (state.startTick < bestStart) {
                    better = true;
                } else if (state.startTick == bestStart
                        && (best == null || member.compareTo(best) < 0)) {
                    better = true;
                }
            }
            if (better) {
                best = member;
                bestFrac = frac;
                bestStart = state.startTick;
            }
        }
        if (best != null) {
            return best;
        }
        // 全部离线/死亡时保留原优势者或回退到任一成员（随后 tick 会按溃散处理）
        if (group.dominant != null && group.members.contains(group.dominant)) {
            return group.dominant;
        }
        return fallback;
    }

    /** 优势者切换后，把组内所有已捕获实体的餐桌归属重定向到新优势者。 */
    private void retargetGroupTables(ServerLevel level, GroupState group) {
        UUID owner = group.dominant;
        if (owner == null) {
            return;
        }
        for (UUID member : group.members) {
            Set<UUID> captured = capturedByOwner.get(member);
            if (captured == null || captured.isEmpty()) {
                continue;
            }
            for (UUID entityId : captured) {
                UUID tableId = entityToTable.get(entityId);
                if (tableId == null) {
                    continue;
                }
                Entity table = level.getEntity(tableId);
                if (table instanceof Table67Entity tableEntity && !tableEntity.isRemoved()) {
                    tableEntity.setDomainOwner(owner);
                }
            }
        }
    }

    /** 无活跃领域时清理全部合并组与合并壳（异常兜底）。 */
    private void clearAllGroups(ServerLevel level) {
        for (GroupState group : new ArrayList<>(groups.values())) {
            detachGroup(level, group);
        }
        groups.clear();
        groupByOwner.clear();
        setDirty();
    }

    /**
     * 生成封闭领域结界壳：遍历包围盒，距离 ∈ [r-0.7, r+0.3] 且可替换的方块位置
     * 放置结界，并记录到 barrierByOwner 以便随完整度消散、溃散时清除。
     */
    private void generateBarrier(ServerLevel level, DomainState state) {
        List<BlockPos> positions = collectBarrierPositions(
                level, state.cx, state.cy, state.cz, state.radius);
        // 渐建：先存待建列表，由 buildBarrierStep 按窗口逐步放置
        barrierPending.put(state.owner, positions);
        barrierByOwner.put(state.owner, new ArrayList<>());
        barrierTotals.put(state.owner, positions.size());
        setDirty();
    }

    /** #23：生成合并壳；与独立领域同样走渐建 + 最后 5s 崩溃。 */
    private void generateGroupBarrier(ServerLevel level, GroupState group) {
        List<BlockPos> positions = collectBarrierPositions(
                level, group.cx, group.cy, group.cz, group.radius);
        group.barrier = new ArrayList<>();
        group.barrierPending = positions;
        group.barrierTotal = positions.size();
        group.startTick = level.getGameTime();
        setDirty();
    }

    /** 收集球壳上可替换方块坐标（独立领域与合并壳共用）。 */
    private static List<BlockPos> collectBarrierPositions(ServerLevel level,
                                                          double centerX, double centerY,
                                                          double centerZ, int radius) {
        List<BlockPos> positions = new ArrayList<>();
        int r = radius;
        int cx = Mth.floor(centerX);
        int cy = Mth.floor(centerY);
        int cz = Mth.floor(centerZ);
        for (int x = cx - r; x <= cx + r; x++) {
            for (int y = cy - r; y <= cy + r; y++) {
                for (int z = cz - r; z <= cz + r; z++) {
                    double dx = x + 0.5D - centerX;
                    double dy = y + 0.5D - centerY;
                    double dz = z + 0.5D - centerZ;
                    double distance = Math.sqrt(dx * dx + dy * dy + dz * dz);
                    if (distance < r - BARRIER_INNER_OFFSET || distance > r + BARRIER_OUTER_OFFSET) {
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

    /** 渐建一步：按已度过时间比例从待建列表放置结界（替换空气），溃散倒放效果。 */
    private void buildBarrierStep(ServerLevel level, DomainState state) {
        List<BlockPos> pending = barrierPending.get(state.owner);
        if (pending == null || pending.isEmpty()) {
            return;
        }
        long elapsed = level.getGameTime() - state.startTick;
        int total = barrierTotals.getOrDefault(state.owner, pending.size());
        int targetPlaced = elapsed >= BARRIER_BUILD_WINDOW
                ? total
                : (int) (total * (elapsed / (double) BARRIER_BUILD_WINDOW));
        List<BlockPos> placed = barrierByOwner.computeIfAbsent(state.owner, k -> new ArrayList<>());
        boolean changed = placeBarrierBatch(level, pending, placed, targetPlaced);
        if (pending.isEmpty()) {
            barrierPending.remove(state.owner);
        }
        if (changed) {
            setDirty();
        }
    }

    /** 从待建列表放置结界方块直到达到目标数量；返回是否有方块变化。 */
    private boolean placeBarrierBatch(ServerLevel level, List<BlockPos> pending,
                                      List<BlockPos> placed, int targetPlaced) {
        BlockState barrierState = R67Blocks.DOMAIN_BARRIER_67.get().defaultBlockState();
        boolean changed = false;
        while (placed.size() < targetPlaced && !pending.isEmpty()) {
            BlockPos pos = pending.remove(0);
            BlockState existing = level.getBlockState(pos);
            if ((existing.isAir() || existing.canBeReplaced()) && level.setBlock(pos, barrierState, 2)) {
                placed.add(pos);
                changed = true;
            }
        }
        return changed;
    }

    /** #23：合并壳渐建一步。 */
    private void buildGroupBarrierStep(ServerLevel level, GroupState group) {
        if (group.barrierPending.isEmpty()) {
            return;
        }
        long elapsed = level.getGameTime() - group.startTick;
        int total = group.barrierTotal;
        int targetPlaced = elapsed >= BARRIER_BUILD_WINDOW
                ? total
                : (int) (total * (elapsed / (double) BARRIER_BUILD_WINDOW));
        if (placeBarrierBatch(level, group.barrierPending, group.barrier, targetPlaced)) {
            setDirty();
        }
    }

    /** #23：合并壳按组完整度消散，最后 5s 迅速崩溃（与独立领域一致）。 */
    private void updateGroupBarrier(ServerLevel level, GroupState group) {
        buildGroupBarrierStep(level, group);
        if (group.barrier.isEmpty() && group.barrierTotal <= 0) {
            return;
        }
        // 组壳维持到最后一个成员结束；仅在其最后 BARRIER_COLLAPSE_WINDOW tick 崩溃
        long remaining = Math.max(0L, group.endTick - level.getGameTime());
        int target = remaining > BARRIER_COLLAPSE_WINDOW
                ? group.barrierTotal
                : (int) (group.barrierTotal * (remaining / (double) BARRIER_COLLAPSE_WINDOW));
        target = Math.max(0, Math.min(target, group.barrier.size()));
        boolean changed = false;
        while (group.barrier.size() > target) {
            BlockPos pos = group.barrier.remove(group.barrier.size() - 1);
            // 按规格无条件清空；setBlock 会加载对应区块，避免未加载区块残留结界
            level.setBlock(pos, Blocks.AIR.defaultBlockState(), 2);
            changed = true;
        }
        if (changed) {
            setDirty();
        }
    }

    /** 按完整度 remaining/duration 移除多余结界（从列表尾部弹出）。 */
    private void updateBarrier(ServerLevel level, DomainState state) {
        buildBarrierStep(level, state);
        List<BlockPos> positions = barrierByOwner.get(state.owner);
        if (positions == null || positions.isEmpty()) {
            return;
        }
        long duration = state.endTick - state.startTick;
        if (duration <= 0L) {
            return;
        }
        // 存续期间保持完整，仅最后 BARRIER_COLLAPSE_WINDOW tick 迅速崩溃
        long remaining = state.remainingTicks(level.getGameTime());
        int total = barrierTotals.getOrDefault(state.owner, positions.size());
        int target = remaining > BARRIER_COLLAPSE_WINDOW
                ? total
                : (int) (total * (remaining / (double) BARRIER_COLLAPSE_WINDOW));

        boolean changed = false;
        while (positions.size() > target) {
            BlockPos pos = positions.remove(positions.size() - 1);
            // 按规格无条件清空；setBlock 会加载对应区块，避免未加载区块残留结界
            level.setBlock(pos, Blocks.AIR.defaultBlockState(), 2);
            changed = true;
        }
        if (changed) {
            setDirty();
        }
    }

    /** 清除该 owner 的全部结界方块。 */
    private void clearBarrier(ServerLevel level, UUID owner) {
        List<BlockPos> positions = barrierByOwner.remove(owner);
        barrierTotals.remove(owner);
        barrierPending.remove(owner);
        if (positions == null || positions.isEmpty()) {
            return;
        }
        for (BlockPos pos : positions) {
            // 按规格无条件清空；setBlock 会加载对应区块，避免未加载区块残留结界
            level.setBlock(pos, Blocks.AIR.defaultBlockState(), 2);
        }
        setDirty();
    }

    /** 异常残留兜底：清除全部结界。 */
    private void clearAllBarriers(ServerLevel level) {
        for (UUID owner : new ArrayList<>(barrierByOwner.keySet())) {
            clearBarrier(level, owner);
        }
    }

    /** #23：清除合并壳已放置的方块并重置组内结界数据。 */
    private void clearGroupBarrier(ServerLevel level, GroupState group) {
        List<BlockPos> placed = group.barrier;
        group.barrier = new ArrayList<>();
        group.barrierPending = new ArrayList<>();
        group.barrierTotal = 0;
        if (placed.isEmpty()) {
            return;
        }
        for (BlockPos pos : placed) {
            // 按规格无条件清空；setBlock 会加载对应区块，避免未加载区块残留结界
            level.setBlock(pos, Blocks.AIR.defaultBlockState(), 2);
        }
        setDirty();
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        ListTag list = new ListTag();
        for (DomainState state : active.values()) {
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
            list.add(entry);
        }
        tag.put(TAG_DOMAINS, list);

        // Fix B：捕获集序列化（owner -> 实体 UUID 列表）
        ListTag capturedList = new ListTag();
        for (Map.Entry<UUID, Set<UUID>> capture : capturedByOwner.entrySet()) {
            if (capture.getValue().isEmpty()) {
                continue;
            }
            CompoundTag captureTag = new CompoundTag();
            captureTag.putUUID("Owner", capture.getKey());
            ListTag ids = new ListTag();
            for (UUID id : capture.getValue()) {
                CompoundTag idTag = new CompoundTag();
                idTag.putUUID("Id", id);
                ids.add(idTag);
            }
            captureTag.put("Entities", ids);
            capturedList.add(captureTag);
        }
        tag.put(TAG_CAPTURED, capturedList);

        // Fix B：NoAi 原值序列化（实体 UUID -> 原值）
        ListTag backupList = new ListTag();
        for (Map.Entry<UUID, Boolean> backup : noAiBackup.entrySet()) {
            CompoundTag backupTag = new CompoundTag();
            backupTag.putUUID("Id", backup.getKey());
            backupTag.putBoolean("NoAi", backup.getValue());
            backupList.add(backupTag);
        }
        tag.put(TAG_NOAI_BACKUP, backupList);


        // Fix D：持久化冷却序列化（owner -> 截止 gameTime）
        ListTag cooldownList = new ListTag();
        for (Map.Entry<UUID, Long> cooldown : cooldownUntil.entrySet()) {
            CompoundTag cooldownTag = new CompoundTag();
            cooldownTag.putUUID("Owner", cooldown.getKey());
            cooldownTag.putLong("Until", cooldown.getValue());
            cooldownList.add(cooldownTag);
        }
        tag.put(TAG_COOLDOWNS, cooldownList);

        // MVP2：结界坐标与初始总数（closed 领域）
        ListTag barrierList = new ListTag();
        for (Map.Entry<UUID, List<BlockPos>> barrier : barrierByOwner.entrySet()) {
            if (barrier.getValue().isEmpty()) {
                continue;
            }
            CompoundTag barrierTag = new CompoundTag();
            barrierTag.putUUID("Owner", barrier.getKey());
            barrierTag.putInt("Total", barrierTotals.getOrDefault(
                    barrier.getKey(), barrier.getValue().size()));
            ListTag posList = new ListTag();
            for (BlockPos pos : barrier.getValue()) {
                CompoundTag posTag = new CompoundTag();
                posTag.putInt("X", pos.getX());
                posTag.putInt("Y", pos.getY());
                posTag.putInt("Z", pos.getZ());
                posList.add(posTag);
            }
            barrierTag.put("Positions", posList);
            barrierList.add(barrierTag);
        }
        tag.put(TAG_BARRIERS, barrierList);

        // MVP2：进食进度序列化（实体 UUID -> EatState）
        ListTag eatList = new ListTag();
        for (Map.Entry<UUID, EatState> eat : eatStates.entrySet()) {
            EatState state = eat.getValue();
            CompoundTag eatTag = new CompoundTag();
            eatTag.putUUID("Id", eat.getKey());
            eatTag.putInt("Level", state.level);
            eatTag.putLong("LastEat", state.lastEatTick);
            eatTag.putLong("NextEat", state.nextEatTick);
            eatTag.putBoolean("Failed", state.failed);
            eatTag.putBoolean("CanSit", state.canSit);
            eatList.add(eatTag);
        }
        tag.put(TAG_EAT_STATES, eatList);

        // 玩家存活名单序列化（owner -> 已完整吃完的实体 UUID）
        ListTag releasedList = new ListTag();
        for (Map.Entry<UUID, Set<UUID>> released : releasedByOwner.entrySet()) {
            if (released.getValue().isEmpty()) {
                continue;
            }
            CompoundTag releasedTag = new CompoundTag();
            releasedTag.putUUID("Owner", released.getKey());
            ListTag ids = new ListTag();
            for (UUID id : released.getValue()) {
                CompoundTag idTag = new CompoundTag();
                idTag.putUUID("Id", id);
                ids.add(idTag);
            }
            releasedTag.put("Entities", ids);
            releasedList.add(releasedTag);
        }
        tag.put(TAG_RELEASED, releasedList);

        // #3：血量检测状态序列化（仅活跃领域）
        ListTag healthList = new ListTag();
        for (UUID owner : active.keySet()) {
            Float frac = lastHealthFrac.get(owner);
            if (frac == null) {
                continue;
            }
            CompoundTag healthTag = new CompoundTag();
            healthTag.putUUID("Owner", owner);
            healthTag.putFloat("Frac", frac);
            healthTag.putLong("LastCheck", lastHealthCheckTick.getOrDefault(owner, 0L));
            healthList.add(healthTag);
        }
        tag.put(TAG_HEALTH_STATES, healthList);

        // #23：合并组与合并壳序列化（组结构、中心/半径、已放置/待建方块）
        ListTag groupList = new ListTag();
        for (GroupState group : groups.values()) {
            if (group.members.isEmpty()) {
                continue;
            }
            CompoundTag groupTag = new CompoundTag();
            groupTag.putUUID("Id", group.id);
            groupTag.putString("Dimension", group.dimension);
            groupTag.putDouble("CX", group.cx);
            groupTag.putDouble("CY", group.cy);
            groupTag.putDouble("CZ", group.cz);
            groupTag.putInt("Radius", group.radius);
            groupTag.putLong("StartTick", group.startTick);
            groupTag.putLong("EndTick", group.endTick);
            putUuidSet(groupTag, "Members", group.members);
            if (group.dominant != null) {
                groupTag.putUUID("Dominant", group.dominant);
            }
            groupTag.putInt("Total", group.barrierTotal);
            putPositions(groupTag, "Barrier", group.barrier);
            putPositions(groupTag, "Pending", group.barrierPending);
            groupList.add(groupTag);
        }
        tag.put(TAG_GROUPS, groupList);
        return tag;
    }

    /** 写入 UUID 集合（用于合并组成员）。 */
    private static void putUuidSet(CompoundTag tag, String key, Set<UUID> ids) {
        ListTag list = new ListTag();
        for (UUID id : ids) {
            CompoundTag entry = new CompoundTag();
            entry.putUUID("Id", id);
            list.add(entry);
        }
        tag.put(key, list);
    }

    /** 读取 UUID 集合。 */
    private static Set<UUID> getUuidSet(CompoundTag tag, String key) {
        Set<UUID> ids = new HashSet<>();
        ListTag list = tag.getList(key, Tag.TAG_COMPOUND);
        for (int i = 0; i < list.size(); i++) {
            ids.add(list.getCompound(i).getUUID("Id"));
        }
        return ids;
    }

    /** 写入方块坐标列表（用于合并壳）。 */
    private static void putPositions(CompoundTag tag, String key, List<BlockPos> positions) {
        ListTag list = new ListTag();
        for (BlockPos pos : positions) {
            CompoundTag entry = new CompoundTag();
            entry.putInt("X", pos.getX());
            entry.putInt("Y", pos.getY());
            entry.putInt("Z", pos.getZ());
            list.add(entry);
        }
        tag.put(key, list);
    }

    /** 读取方块坐标列表。 */
    private static List<BlockPos> getPositions(CompoundTag tag, String key) {
        List<BlockPos> positions = new ArrayList<>();
        ListTag list = tag.getList(key, Tag.TAG_COMPOUND);
        for (int i = 0; i < list.size(); i++) {
            CompoundTag entry = list.getCompound(i);
            positions.add(new BlockPos(
                    entry.getInt("X"), entry.getInt("Y"), entry.getInt("Z")));
        }
        return positions;
    }

    public static DomainManager load(CompoundTag tag, HolderLookup.Provider registries) {
        DomainManager manager = new DomainManager();
        ListTag list = tag.getList(TAG_DOMAINS, Tag.TAG_COMPOUND);
        for (int i = 0; i < list.size(); i++) {
            CompoundTag entry = list.getCompound(i);
            UUID owner = entry.getUUID("Owner");
            manager.active.put(owner, new DomainState(
                    owner,
                    entry.getString("Dimension"),
                    entry.getDouble("CX"),
                    entry.getDouble("CY"),
                    entry.getDouble("CZ"),
                    entry.getInt("Radius"),
                    entry.getLong("StartTick"),
                    entry.getLong("EndTick"),
                    entry.getBoolean("Open")));
        }

        ListTag capturedList = tag.getList(TAG_CAPTURED, Tag.TAG_COMPOUND);
        for (int i = 0; i < capturedList.size(); i++) {
            CompoundTag captureTag = capturedList.getCompound(i);
            UUID owner = captureTag.getUUID("Owner");
            Set<UUID> ids = new HashSet<>();
            ListTag entities = captureTag.getList("Entities", Tag.TAG_COMPOUND);
            for (int j = 0; j < entities.size(); j++) {
                ids.add(entities.getCompound(j).getUUID("Id"));
            }
            if (!ids.isEmpty()) {
                manager.capturedByOwner.put(owner, ids);
            }
        }

        ListTag backupList = tag.getList(TAG_NOAI_BACKUP, Tag.TAG_COMPOUND);
        for (int i = 0; i < backupList.size(); i++) {
            CompoundTag backupTag = backupList.getCompound(i);
            manager.noAiBackup.put(backupTag.getUUID("Id"), backupTag.getBoolean("NoAi"));
        }

        ListTag cooldownList = tag.getList(TAG_COOLDOWNS, Tag.TAG_COMPOUND);
        for (int i = 0; i < cooldownList.size(); i++) {
            CompoundTag cooldownTag = cooldownList.getCompound(i);
            manager.cooldownUntil.put(cooldownTag.getUUID("Owner"), cooldownTag.getLong("Until"));
        }

        // MVP2：结界还原（世界中的方块本身已随区块存档，这里只恢复管理列表）
        ListTag barrierList = tag.getList(TAG_BARRIERS, Tag.TAG_COMPOUND);
        for (int i = 0; i < barrierList.size(); i++) {
            CompoundTag barrierTag = barrierList.getCompound(i);
            UUID owner = barrierTag.getUUID("Owner");
            List<BlockPos> positions = new ArrayList<>();
            ListTag posList = barrierTag.getList("Positions", Tag.TAG_COMPOUND);
            for (int j = 0; j < posList.size(); j++) {
                CompoundTag posTag = posList.getCompound(j);
                positions.add(new BlockPos(
                        posTag.getInt("X"), posTag.getInt("Y"), posTag.getInt("Z")));
            }
            if (!positions.isEmpty()) {
                manager.barrierByOwner.put(owner, positions);
                int total = barrierTag.getInt("Total");
                manager.barrierTotals.put(owner, total > 0 ? total : positions.size());
            }
        }

        // MVP2：进食进度还原
        ListTag eatList = tag.getList(TAG_EAT_STATES, Tag.TAG_COMPOUND);
        for (int i = 0; i < eatList.size(); i++) {
            CompoundTag eatTag = eatList.getCompound(i);
            manager.eatStates.put(eatTag.getUUID("Id"), new EatState(
                    eatTag.getInt("Level"),
                    eatTag.getLong("LastEat"),
                    eatTag.getLong("NextEat"),
                    eatTag.getBoolean("Failed"),
                    eatTag.getBoolean("CanSit")));
        }

        // 丢弃不属于任何捕获集的残留进食状态
        Set<UUID> capturedIds = new HashSet<>();
        for (Set<UUID> ids : manager.capturedByOwner.values()) {
            capturedIds.addAll(ids);
        }
        manager.eatStates.keySet().retainAll(capturedIds);

        // 玩家存活名单还原
        ListTag releasedList = tag.getList(TAG_RELEASED, Tag.TAG_COMPOUND);
        for (int i = 0; i < releasedList.size(); i++) {
            CompoundTag releasedTag = releasedList.getCompound(i);
            UUID owner = releasedTag.getUUID("Owner");
            Set<UUID> ids = new HashSet<>();
            ListTag entities = releasedTag.getList("Entities", Tag.TAG_COMPOUND);
            for (int j = 0; j < entities.size(); j++) {
                ids.add(entities.getCompound(j).getUUID("Id"));
            }
            if (!ids.isEmpty()) {
                manager.releasedByOwner.put(owner, ids);
            }
        }

        // #3：血量检测状态还原（仅保留仍有活跃领域的 owner）
        ListTag healthList = tag.getList(TAG_HEALTH_STATES, Tag.TAG_COMPOUND);
        for (int i = 0; i < healthList.size(); i++) {
            CompoundTag healthTag = healthList.getCompound(i);
            UUID owner = healthTag.getUUID("Owner");
            if (!manager.active.containsKey(owner)) {
                continue;
            }
            manager.lastHealthFrac.put(owner, healthTag.getFloat("Frac"));
            manager.lastHealthCheckTick.put(owner, healthTag.getLong("LastCheck"));
        }

        // #23：合并组与合并壳还原。
        // 世界中已放置的壳方块随区块存档保留，这里恢复组结构、中心/半径与方块管理列表。
        ListTag groupList = tag.getList(TAG_GROUPS, Tag.TAG_COMPOUND);
        Set<UUID> groupedOwners = new HashSet<>();
        for (int i = 0; i < groupList.size(); i++) {
            CompoundTag groupTag = groupList.getCompound(i);
            UUID groupId = groupTag.getUUID("Id");
            if (manager.groups.containsKey(groupId)) {
                continue;
            }
            Set<UUID> members = getUuidSet(groupTag, "Members");
            // 只保留仍有活跃封闭领域且未被其他组占用的成员；组内个别成员已溃散时合并壳仍需保留
            members.removeIf(member -> {
                DomainState memberState = manager.active.get(member);
                return memberState == null || memberState.open
                        || groupedOwners.contains(member);
            });
            if (members.isEmpty()) {
                continue;
            }
            GroupState group = new GroupState(groupId, groupTag.getString("Dimension"));
            group.members.addAll(members);
            group.cx = groupTag.getDouble("CX");
            group.cy = groupTag.getDouble("CY");
            group.cz = groupTag.getDouble("CZ");
            group.radius = groupTag.getInt("Radius");
            group.startTick = groupTag.getLong("StartTick");
            group.endTick = manager.maxMemberEndTick(group);
            if (groupTag.contains("Dominant")) {
                UUID dominant = groupTag.getUUID("Dominant");
                if (group.members.contains(dominant)) {
                    group.dominant = dominant;
                }
            }
            group.barrier = getPositions(groupTag, "Barrier");
            group.barrierPending = getPositions(groupTag, "Pending");
            int total = groupTag.getInt("Total");
            group.barrierTotal = total > 0
                    ? total : group.barrier.size() + group.barrierPending.size();
            if (group.radius <= 0) {
                manager.recomputeGroupGeometry(group);
            }
            manager.groups.put(group.id, group);
            for (UUID member : group.members) {
                groupedOwners.add(member);
                manager.groupByOwner.put(member, group.id);
            }
        }

        // 载入后由首个 tick 在各维度重新冻结可解析的捕获 Mob；餐桌按捕获实体惰性重建
        manager.freezeRestorePending = !manager.capturedByOwner.isEmpty();
        return manager;
    }

    /** 溃散原因对应 lang 键。 */
    private enum CollapseReason {
        EXPIRED("message.restaurant67.domain_expired"),
        OWNER_GONE("message.restaurant67.owner_gone"),
        OWNER_WEAK("message.restaurant67.owner_weak"),
        /** 蹲下右键专属道具手动收起：3 秒内完整度压到 0。 */
        MANUAL("message.restaurant67.domain_manual_close");

        private final String messageKey;

        CollapseReason(String messageKey) {
            this.messageKey = messageKey;
        }
    }
}
