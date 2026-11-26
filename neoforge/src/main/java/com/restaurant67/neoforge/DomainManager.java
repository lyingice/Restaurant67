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

    private static final int EFFECT_DURATION = 60;
    private static final int EFFECT_REFRESH_THRESHOLD = 20;

    /** 15 秒（300 tick）无进食即死。 */
    private static final int STARVE_TICKS = 300;
    /** 进食判定间隔 5 秒（100 tick）。 */
    private static final int EAT_INTERVAL_TICKS = 100;
    /** 基础失败概率，实际为 0.025 * (level + 1)。 */
    private static final double EAT_FAIL_BASE = 0.025D;
    /** 进石效果持续时间（刷新）。 */
    private static final int JINSHI_DURATION = 400;

    /** 餐桌缩放基准：宽 0.6、高 1.8 的生物对应 scale=1。 */
    private static final double TABLE_BASE_WIDTH = 0.6D;
    private static final double TABLE_BASE_HEIGHT = 1.8D;
    private static final double TABLE_SCALE_MIN = 0.5D;
    private static final double TABLE_SCALE_MAX = 6.0D;
    /** 椅面高度系数（15/16，可调）：餐桌 y + 0.94*scale 即生物落座高度。 */
    private static final double SEAT_HEIGHT_FACTOR = 0.55D;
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

    /** 实体 UUID -> 该实体对应的餐桌实体 UUID（不持久化，读档后按捕获重建）。 */
    private final Map<UUID, UUID> entityToTable = new HashMap<>();

    /** 实体 UUID -> 捕获时的朝向（度）。坐姿面向由此固定；不持久化，读档后取实体自身朝向。 */
    private final Map<UUID, Float> seatYaw = new HashMap<>();

    /** 实体 UUID -> 进食进度。 */
    private final Map<UUID, EatState> eatStates = new HashMap<>();

    /** owner UUID -> 该封闭领域生成的结界方块坐标。 */
    private final Map<UUID, List<BlockPos>> barrierByOwner = new HashMap<>();

    /** owner UUID -> 结界初始总数，用于按完整度计算应保留数量。 */
    private final Map<UUID, Integer> barrierTotals = new HashMap<>();
    /** 待渐建的结界坐标（展开时计算，按建立窗口逐步放置）。 */
    private final Map<UUID, List<BlockPos>> barrierPending = new HashMap<>();

    /** 正在执行强秒杀的实体，用于放行其伤害事件（含 wang_pei 与 kill 兜底）。 */
    private final Set<UUID> forceKilling = new HashSet<>();

    /** 存档载入后是否需要为可解析的 Mob 重设 NoAi(true)。 */
    private boolean freezeRestorePending;

    public DomainManager() {
    }

    /** 取（或创建）该维度对应的领域数据。 */
    public static DomainManager get(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(
                new SavedData.Factory<>(DomainManager::new, DomainManager::load, null),
                DATA_NAME);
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
        setDirty();

        // 清理同 owner 的异常残留结界（正常流程因冷却不会存在）
        clearBarrier(level, ownerId);
        announceOpen(level, state);
        // 封闭领域生成结界壳；开放领域无结界
        if (!open) {
            generateBarrier(level, state);
        }
        controlEntities(level, state);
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
            // 完整度消散：剩余时间比例越低，结界被移除得越多
            updateBarrier(level, state);
            // 半径扫描纳入新进入的实体，随后对全部已捕获实体持续压制
            controlEntities(level, state);
            enforceCaptured(level, state);
        }
    }

    /** 领域溃散：还原捕获实体、清理餐桌/结界、移除数据、播放音效、写入持久化冷却并提示原因。 */
    private void collapse(ServerLevel level, DomainState state, CollapseReason reason) {
        if (active.remove(state.owner) == null) {
            return;
        }
        setDirty();

        // 先清理该领域的结界与捕获生物（EXPIRED 与 OWNER_GONE 溃散同样处理）
        clearBarrier(level, state.owner);
        releaseCaptured(level, state.owner);

        // Fix D：冷却写入 overworld 的 manager，跨维度与退出重连均有效
        MinecraftServer server = level.getServer();
        ServerLevel overworld = server.overworld();
        long now = overworld.getGameTime();
        DomainManager overworldManager = get(overworld);
        overworldManager.cooldownUntil.put(state.owner, now + R67Config.COOLDOWN_TICKS.get());
        overworldManager.setDirty();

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
        double r = state.radius;
        AABB area = new AABB(state.cx - r, state.cy - r, state.cz - r,
                state.cx + r, state.cy + r, state.cz + r);
        for (LivingEntity entity : level.getEntitiesOfClass(LivingEntity.class, area)) {
            if (!state.isInside(entity.getX(), entity.getY(), entity.getZ())) {
                continue;
            }
            if (isExempt(entity, state)) {
                continue;
            }
            // 捕获新进入的实体并立即压制；已捕获实体稍后由 enforceCaptured 持续压制
            if (captureEntity(level, state, entity)) {
                enforceControl(entity, state);
            }
        }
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

        boolean canSit = entity instanceof Mob;
        long now = level.getGameTime();
        // 重叠领域时不重置已有进食进度
        if (!eatStates.containsKey(id)) {
            eatStates.put(id, new EatState(0, now, now + EAT_INTERVAL_TICKS, false, canSit));
        }
        if (canSit && !entityToTable.containsKey(id)) {
            // 记录捕获瞬间的朝向，供坐姿面向锁定
            seatYaw.putIfAbsent(id, entity.getYRot());
            double scale = tableScaleFor(entity);
            spawnTable(level, id, entity, scale, entity.getYRot());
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
                            double scale, float creatureYaw) {
        EntityType<Table67Entity> type = R67EntityTypes.TABLE_67.get();
        Table67Entity table = type.create(level);
        if (table == null) {
            return;
        }
        // 餐桌原点落在地面（生物原脚部高度），椅面在其上 0.94*scale，生物抬升落座
        table.setPos(entity.getX(), entity.getY(), entity.getZ());
        table.setYRot(creatureYaw);
        table.setTableScale((float) scale);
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
     */
    private void enforceCaptured(ServerLevel level, DomainState state) {
        Set<UUID> captured = capturedByOwner.get(state.owner);
        if (captured == null || captured.isEmpty()) {
            return;
        }
        long now = level.getGameTime();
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

            EatState eatState = eatStates.computeIfAbsent(id, k -> new EatState(
                    0, now, now + EAT_INTERVAL_TICKS, false, living instanceof Mob));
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
                    spawnTable(level, id, living, tableScaleFor(living), seatYawAngle);
                    UUID rebuiltId = entityToTable.get(id);
                    Entity rebuilt = rebuiltId == null ? null : level.getEntity(rebuiltId);
                    if (rebuilt instanceof Table67Entity rebuiltTable && !rebuiltTable.isRemoved()) {
                        table = rebuiltTable;
                    }
                }
            }

            // 进食判定；返回 true 表示已执行强秒杀，需要清理捕获记录
            if (enforceEating(level, state, living, eatState, now)) {
                iterator.remove();
                releaseEntityIfUnreferenced(level, id);
                releaseRuntimeState(level, id);
                setDirty();
                continue;
            }

            // 效果层与直接强制层；NoAi 每 tick 保持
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

            // 坐姿锚定：每 tick 固定到椅面中心并面向餐桌；骑乘关系丢失时补骑
            if (table != null) {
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
     * @return true 表示已触发 15 秒死期强秒杀
     */
    private boolean enforceEating(ServerLevel level, DomainState state, LivingEntity entity,
                                  EatState eatState, long now) {
        // 15 秒死期：以最近一次成功进食为准；不能进食者永不刷新
        if (now - eatState.lastEatTick >= STARVE_TICKS) {
            forceKill(level, entity);
            return true;
        }

        // 每 5 秒判定一次；失败后停止进食，等待死期
        if (eatState.canSit && !eatState.failed && now >= eatState.nextEatTick) {
            eatState.nextEatTick = now + EAT_INTERVAL_TICKS;
            double probability = EAT_FAIL_BASE * (eatState.level + 1);
            if (level.random.nextDouble() < probability) {
                eatState.failed = true;
                notifyEatFailed(level, state, entity);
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
        entity.removeEffect(MobEffects.WEAKNESS);
        entity.removeEffect(MobEffects.GLOWING);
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
        if (isInsideActiveDomain(event.getEntity())) {
            event.setCanceled(true);
            return;
        }
        Entity attacker = event.getSource().getEntity();
        if (attacker instanceof LivingEntity living && isInsideActiveDomain(living)) {
            event.setCanceled(true);
        }
    }

    /** Fix C：伤害兜底：攻击者或受害者任一方在领域内都将伤害归零。 */
    @SubscribeEvent
    public static void onLivingDamage(LivingDamageEvent.Pre event) {
        if (event.getSource().is(WANG_PEI) || isForceKilling(event.getEntity())) {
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
        if (!server.isRunning()) {
            return;
        }
        for (ServerLevel level : server.getAllLevels()) {
            DomainManager manager = get(level);
            // Fix E：无领域、无捕获、无结界残留时跳过，降低空转开销
            if (manager.active.isEmpty() && manager.capturedByOwner.isEmpty()
                    && manager.barrierByOwner.isEmpty()) {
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
        if (manager.active.isEmpty()) {
            return false;
        }
        return manager.containsInside(entity.getX(), entity.getY(), entity.getZ());
    }

    private boolean containsInside(double x, double y, double z) {
        // Fix E：空领域短路
        if (active.isEmpty()) {
            return false;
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

    /** 当前活跃领域的只读快照，供网络同步汇总。 */
    public List<DomainState> activeDomains() {
        return new ArrayList<>(active.values());
    }

    /**
     * 生成封闭领域结界壳：遍历包围盒，距离 ∈ [r-0.7, r+0.3] 且可替换的方块位置
     * 放置结界，并记录到 barrierByOwner 以便随完整度消散、溃散时清除。
     */
    private void generateBarrier(ServerLevel level, DomainState state) {
        List<BlockPos> positions = new ArrayList<>();
        int r = state.radius;
        int cx = Mth.floor(state.cx);
        int cy = Mth.floor(state.cy);
        int cz = Mth.floor(state.cz);
        for (int x = cx - r; x <= cx + r; x++) {
            for (int y = cy - r; y <= cy + r; y++) {
                for (int z = cz - r; z <= cz + r; z++) {
                    double dx = x + 0.5D - state.cx;
                    double dy = y + 0.5D - state.cy;
                    double dz = z + 0.5D - state.cz;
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

        // 渐建：先存待建列表，由 buildBarrierStep 按窗口逐步放置
        barrierPending.put(state.owner, positions);
        barrierByOwner.put(state.owner, new ArrayList<>());
        barrierTotals.put(state.owner, positions.size());
        setDirty();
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
        if (pending.isEmpty()) {
            barrierPending.remove(state.owner);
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
        return tag;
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

        // 载入后由首个 tick 在各维度重新冻结可解析的捕获 Mob；餐桌按捕获实体惰性重建
        manager.freezeRestorePending = !manager.capturedByOwner.isEmpty();
        return manager;
    }

    /** 溃散原因对应 lang 键。 */
    private enum CollapseReason {
        EXPIRED("message.restaurant67.domain_expired"),
        OWNER_GONE("message.restaurant67.owner_gone");

        private final String messageKey;

        CollapseReason(String messageKey) {
            this.messageKey = messageKey;
        }
    }
}
