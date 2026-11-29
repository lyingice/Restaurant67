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
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * 扎啤石螺母（公厕领域）数据与运行期控制（EXPANSION §F）。
 *
 * <p>owner-keyed SavedData，每维度一份。展开时：
 * <ol>
 *   <li>封闭式向 {@link SealedRegions} 注册 type="toilet" 的结界球（lead 的 DomainProtectionEvents 统一保护）；</li>
 *   <li>必中术式：选取视野内/范围内目标，先查 {@link SureHitNeutralizer#isNeutralized}，
 *       未被反制则生成公厕实体并把被命中者硬控在马桶上（骑乘 + 定身）；</li>
 *   <li>生成黄金巨蟒（大便）实体；随后每 3 秒刷新一个无攻击围观实体；</li>
 *   <li>存活围观数达到 5 → 被命中者羞愧执行三分支：
 *       有作弊权限 → 自己执行 /kill；局域网非房主 → disconnect；否则 forceKill 秒杀。
 *       非玩家生物直接 forceKill。</li>
 * </ol>
 *
 * <p>溃散（到期/使用者消失/被命中者消失）时 removeSphere、清理全部实体并释放被硬控者。
 * 三种实体均 noSave，读档后按持久化的围观计数重建。
 */
public final class ToiletDomainManager extends SavedData {

    private static final String DATA_NAME = "restaurant67_toilet_domains";
    private static final String TAG_DOMAINS = "Domains";

    /** SealedRegions 聚合用的领域类型键。 */
    public static final String SEAL_TYPE = "toilet";
    /** 封闭式基础半径（格）；开放式×2。 */
    public static final int BASE_RADIUS = 12;
    /** 领域持续时间（tick）：1200 = 60 秒。 */
    public static final int DURATION_TICKS = 1200;
    /** 触发羞愧所需的存活围观数。 */
    public static final int MAX_SPECTATORS = 5;
    /** 围观刷新间隔（tick）：60 = 3 秒。 */
    private static final int SPECTATOR_INTERVAL = 60;
    /** 围观总生成上限（含被玩家击杀后的补员），防无限刷新。 */
    private static final int MAX_TOTAL_SPAWNS = 12;
    /** 单维度同时活跃公厕领域上限（防滥用）。 */
    private static final int MAX_ACTIVE = 8;
    /** 必中目标选取：视野射线长度。 */
    private static final double PICK_RANGE = 32.0D;

    /** 复用既有 wang_pei 伤害类型（已在 bypass 标签中），避免新增共享伤害类型文件。 */
    private static final ResourceKey<DamageType> WANG_PEI = ResourceKey.create(
            Registries.DAMAGE_TYPE,
            ResourceLocation.fromNamespaceAndPath(R67Constants.MOD_ID, "wang_pei"));

    /** owner UUID -> 公厕领域。每玩家全局至多一个。 */
    private final Map<UUID, ToiletDomainState> active = new HashMap<>();

    public ToiletDomainManager() {
    }

    /** 取（或创建）该维度对应的公厕领域数据（1.21.1 使用 SavedData.Factory）。 */
    public static ToiletDomainManager get(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(
                new SavedData.Factory<>(ToiletDomainManager::new, ToiletDomainManager::load, null),
                DATA_NAME);
    }

    public boolean hasActive(UUID owner) {
        return active.containsKey(owner);
    }

    /** 跨维度判定该 owner 是否已有活跃公厕领域。 */
    public static boolean hasActiveGlobal(MinecraftServer server, UUID owner) {
        for (ServerLevel level : server.getAllLevels()) {
            if (get(level).hasActive(owner)) {
                return true;
            }
        }
        return false;
    }

    /** 当前活跃领域只读快照，供网络同步汇总。 */
    public List<ToiletDomainState> activeDomains() {
        return new ArrayList<>(active.values());
    }

    /**
     * 展开公厕领域。
     *
     * @param open true=开放式（半径×2、无结界）；false=封闭式（注册 SealedRegions）
     * @return false 表示已有活跃领域或本维度达到上限
     */
    public boolean deploy(ServerPlayer owner, ServerLevel level, boolean open) {
        UUID ownerId = owner.getUUID();
        if (hasActiveGlobal(level.getServer(), ownerId) || active.size() >= MAX_ACTIVE) {
            return false;
        }
        long now = level.getGameTime();
        int radius = BASE_RADIUS * (open ? 2 : 1);
        ToiletDomainState state = new ToiletDomainState(
                ownerId, level.dimension().location().toString(),
                owner.getX(), owner.getY(), owner.getZ(),
                radius, now, now + DURATION_TICKS, open);
        state.nextSpectatorTick = now + SPECTATOR_INTERVAL;
        active.put(ownerId, state);
        setDirty();

        // 封闭式结界球：交给 lead 的 DomainProtectionEvents 统一保护
        if (!open) {
            SealedRegions.addSphere(level, ownerId, SEAL_TYPE, state.cx, state.cy, state.cz, radius,
                    state.startTick, state.endTick);
        }
        R67Chat.sayAsPlayer(level, owner, "扎啤石螺母！领域展开——公厕降临！");
        owner.displayClientMessage(Component.translatable(
                open ? "message.restaurant67.toilet.on_open" : "message.restaurant67.toilet.on"), true);
        level.playSound(null, state.cx, state.cy, state.cz,
                R67Sounds.DOMAIN_OPEN.get(), SoundSource.PLAYERS, 0.8F, 0.8F);

        // 必中术式：先选目标，再查反制；被反制则跳过本次必中（领域仍展开）
        LivingEntity victim = findVictim(owner, level, state);
        if (victim != null) {
            if (SureHitNeutralizer.isNeutralized(level, victim)) {
                owner.displayClientMessage(
                        Component.translatable("message.restaurant67.toilet.neutralized"), true);
            } else {
                state.victim = victim.getUUID();
                spawnToilet(level, state, victim);
                enforceControl(level, state, victim);
                setDirty();
            }
        }
        spawnPython(level, state);
        ToiletNetwork.syncDimension(level);
        return true;
    }

    /** 服务端每 tick 驱动：溃散判定、硬控续期、围观渐增与羞愧触发。 */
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
            // 读档后首个 tick：重建 noSave 实体
            if (state.respawnPending) {
                state.respawnPending = false;
                respawnEntities(level, state);
                if (!active.containsKey(state.owner)) {
                    continue;
                }
            }

            LivingEntity victim = resolveVictim(server, level, state);
            if (state.victim != null && victim == null) {
                // 被命中者消失（含羞愧 disconnect）：领域随之溃散
                broadcast(level, Component.translatable("message.restaurant67.toilet.victim_gone"));
                collapse(level, state);
                continue;
            }
            if (victim != null && !victim.isAlive()) {
                // 被命中者已死（羞愧或其他原因）：释放硬控、清掉公厕，领域保留到到期
                releaseVictim(state, victim);
                discardById(level, state.toiletId);
                state.toiletId = null;
                state.victim = null;
                setDirty();
                victim = null;
            } else if (victim != null) {
                enforceControl(level, state, victim);
            }

            // 围观渐增：存活数不足 5 且未到总上限时按间隔补员
            int alive = countAliveSpectators(level, state);
            if (alive < MAX_SPECTATORS && state.spectatorCount < MAX_TOTAL_SPAWNS
                    && now >= state.nextSpectatorTick) {
                spawnSpectator(level, state, victim);
                state.spectatorCount++;
                state.nextSpectatorTick = now + SPECTATOR_INTERVAL;
                setDirty();
                ToiletNetwork.syncDimension(level);
                alive = countAliveSpectators(level, state);
            }
            // 围观群众始终盯着被命中者
            if (victim != null) {
                for (UUID id : state.spectatorIds) {
                    if (level.getEntity(id) instanceof Mob mob) {
                        mob.getLookControl().setLookAt(victim, 30.0F, 30.0F);
                    }
                }
            }
            // 羞愧三分支：存活围观达到 5 且尚未执行过
            if (alive >= MAX_SPECTATORS && !state.shameDone && victim != null && victim.isAlive()) {
                state.shameDone = true;
                setDirty();
                executeShame(level, state, victim);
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

    /** 溃散：移除结界球、清理公厕/巨蟒/围观实体、释放被硬控者。 */
    public void collapse(ServerLevel level, ToiletDomainState state) {
        active.remove(state.owner);
        if (!state.open) {
            SealedRegions.removeSphere(level, state.owner, SEAL_TYPE);
        }
        LivingEntity victim = resolveVictim(level.getServer(), level, state);
        if (victim != null) {
            releaseVictim(state, victim);
        }
        discardById(level, state.toiletId);
        discardById(level, state.pythonId);
        for (UUID id : state.spectatorIds) {
            discardById(level, id);
        }
        state.spectatorIds.clear();
        setDirty();
        ToiletNetwork.syncDimension(level);
        level.playSound(null, state.cx, state.cy, state.cz,
                R67Sounds.DOMAIN_CLOSE.get(), SoundSource.PLAYERS, 0.7F, 0.7F);
        ServerPlayer owner = level.getServer().getPlayerList().getPlayer(state.owner);
        if (owner != null) {
            owner.displayClientMessage(
                    Component.translatable("message.restaurant67.toilet.collapse"), true);
        }
    }

    // ------------------------------------------------------------------
    // 必中目标与硬控
    // ------------------------------------------------------------------

    /** 必中目标：优先使用者视野射线命中的生物，否则取领域内最近生物（排除使用者与本模块实体）。 */
    private static LivingEntity findVictim(ServerPlayer owner, ServerLevel level, ToiletDomainState state) {
        HitResult hit = owner.pick(PICK_RANGE, 0.0F, false);
        if (hit instanceof EntityHitResult entityHit
                && entityHit.getEntity() instanceof LivingEntity living
                && living != owner && living.isAlive() && !isOurEntity(living)) {
            return living;
        }
        double r = state.radius;
        AABB box = new AABB(state.cx - r, state.cy - r, state.cz - r,
                state.cx + r, state.cy + r, state.cz + r);
        LivingEntity best = null;
        double bestDist = Double.MAX_VALUE;
        for (LivingEntity living : level.getEntitiesOfClass(LivingEntity.class, box)) {
            if (living == owner || !living.isAlive() || living.isSpectator() || isOurEntity(living)) {
                continue;
            }
            double dist = living.distanceToSqr(owner);
            if (dist < bestDist) {
                bestDist = dist;
                best = living;
            }
        }
        return best;
    }

    /** 是否本模块自有实体（巨蟒/围观不能作为必中目标）。 */
    private static boolean isOurEntity(Entity entity) {
        return entity.getType() == ToiletEntityTypes.PUBLIC_TOILET.get()
                || entity.getType() == ToiletEntityTypes.GOLDEN_PYTHON.get()
                || entity.getType() == ToiletEntityTypes.SPECTATOR_MOB.get();
    }

    /** 按 UUID 解析被命中者（玩家跨维度视为消失）；可能已死亡，调用方自行判断。 */
    private static LivingEntity resolveVictim(MinecraftServer server, ServerLevel level, ToiletDomainState state) {
        if (state.victim == null) {
            return null;
        }
        ServerPlayer player = server.getPlayerList().getPlayer(state.victim);
        if (player != null) {
            return player.level() == level ? player : null;
        }
        if (level.getEntity(state.victim) instanceof LivingEntity living) {
            return living;
        }
        return null;
    }

    /** 硬控续期：强制续骑公厕、清零速度；Mob 冻结 NoAi，玩家补缓慢防挣脱。 */
    private void enforceControl(ServerLevel level, ToiletDomainState state, LivingEntity victim) {
        Entity toilet = state.toiletId == null ? null : level.getEntity(state.toiletId);
        if (toilet == null || toilet.isRemoved()) {
            spawnToilet(level, state, victim);
            toilet = state.toiletId == null ? null : level.getEntity(state.toiletId);
        }
        if (toilet != null && victim.getVehicle() != toilet) {
            victim.startRiding(toilet, true);
        }
        victim.setDeltaMovement(Vec3.ZERO);
        if (victim instanceof Mob mob) {
            if (!state.hadNoAiBackup) {
                state.victimNoAiBackup = mob.isNoAi();
                state.hadNoAiBackup = true;
            }
            mob.setNoAi(true);
            mob.getNavigation().stop();
            mob.setTarget(null);
        } else if (victim instanceof ServerPlayer player) {
            // 骑乘已限制移动；缓慢效果覆盖「下座→续骑」之间的单 tick 缝隙
            player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 40, 4, false, false, false));
        }
    }

    /** 释放被硬控者：下座、还原 NoAi、移除缓慢。 */
    private static void releaseVictim(ToiletDomainState state, LivingEntity victim) {
        victim.stopRiding();
        if (victim instanceof Mob mob && state.hadNoAiBackup) {
            mob.setNoAi(state.victimNoAiBackup);
        }
        if (victim instanceof ServerPlayer player) {
            player.removeEffect(MobEffects.MOVEMENT_SLOWDOWN);
        }
    }

    // ------------------------------------------------------------------
    // 实体生成
    // ------------------------------------------------------------------

    /** 在被命中者脚底生成公厕并立即骑乘。 */
    private void spawnToilet(ServerLevel level, ToiletDomainState state, LivingEntity victim) {
        PublicToiletEntity toilet = ToiletEntityTypes.PUBLIC_TOILET.get().create(level);
        if (toilet == null) {
            return;
        }
        toilet.moveTo(victim.getX(), victim.getY(), victim.getZ(), victim.getYRot(), 0.0F);
        toilet.setDomainOwner(state.owner);
        level.addFreshEntity(toilet);
        state.toiletId = toilet.getUUID();
        victim.startRiding(toilet, true);
    }

    /** 在领域中心附近生成黄金巨蟒（大便）。 */
    private void spawnPython(ServerLevel level, ToiletDomainState state) {
        GoldenPythonEntity python = ToiletEntityTypes.GOLDEN_PYTHON.get().create(level);
        if (python == null) {
            return;
        }
        double x = state.cx + 1.5D;
        double z = state.cz + 1.5D;
        int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, Mth.floor(x), Mth.floor(z));
        if (Math.abs(y - state.cy) > 8) {
            y = Mth.floor(state.cy);
        }
        python.moveTo(x, y, z, level.random.nextFloat() * 360.0F, 0.0F);
        python.setCustomName(Component.translatable("entity.restaurant67.golden_python"));
        python.setCustomNameVisible(true);
        level.addFreshEntity(python);
        state.pythonId = python.getUUID();
    }

    /** 在被命中者（或领域中心）周围随机刷新一个围观群众。 */
    private void spawnSpectator(ServerLevel level, ToiletDomainState state, LivingEntity victim) {
        SpectatorMobEntity spectator = ToiletEntityTypes.SPECTATOR_MOB.get().create(level);
        if (spectator == null) {
            return;
        }
        double anchorX = victim != null ? victim.getX() : state.cx;
        double anchorY = victim != null ? victim.getY() : state.cy;
        double anchorZ = victim != null ? victim.getZ() : state.cz;
        double angle = level.random.nextDouble() * Math.PI * 2.0D;
        double dist = 2.0D + level.random.nextDouble() * 3.0D;
        double x = anchorX + Math.cos(angle) * dist;
        double z = anchorZ + Math.sin(angle) * dist;
        int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, Mth.floor(x), Mth.floor(z));
        if (Math.abs(y - anchorY) > 8) {
            y = Mth.floor(anchorY);
        }
        spectator.moveTo(x, y, z, (float) Math.toDegrees(Math.atan2(anchorZ - z, anchorX - x)) - 90.0F, 0.0F);
        spectator.setCustomName(Component.translatable("entity.restaurant67.spectator_mob"));
        spectator.setCustomNameVisible(true);
        level.addFreshEntity(spectator);
        state.spectatorIds.add(spectator.getUUID());
    }

    /** 读档重建：noSave 实体不随存档保存，按持久化计数重新生成。 */
    private void respawnEntities(ServerLevel level, ToiletDomainState state) {
        LivingEntity victim = resolveVictim(level.getServer(), level, state);
        if (state.victim != null && victim == null) {
            collapse(level, state);
            return;
        }
        if (victim != null && victim.isAlive()) {
            spawnToilet(level, state, victim);
            enforceControl(level, state, victim);
        } else {
            state.victim = null;
        }
        spawnPython(level, state);
        int target = Math.min(state.spectatorCount, MAX_SPECTATORS);
        for (int i = 0; i < target; i++) {
            spawnSpectator(level, state, victim);
        }
        setDirty();
    }

    private int countAliveSpectators(ServerLevel level, ToiletDomainState state) {
        int alive = 0;
        for (UUID id : state.spectatorIds) {
            Entity entity = level.getEntity(id);
            if (entity != null && entity.isAlive()) {
                alive++;
            }
        }
        return alive;
    }

    private static void discardById(ServerLevel level, UUID id) {
        if (id == null) {
            return;
        }
        Entity entity = level.getEntity(id);
        if (entity != null) {
            entity.discard();
        }
    }

    // ------------------------------------------------------------------
    // 羞愧三分支
    // ------------------------------------------------------------------

    /**
     * 围观达到 5 的羞愧处刑：
     * (1) 有作弊权限 → 以本人名义执行 /kill（动用指令）；
     * (2) 局域网且非房主 → disconnect 退出服务器；
     * (3) 兜底 → forceKill 秒杀。非玩家生物直接 forceKill。
     */
    private void executeShame(ServerLevel level, ToiletDomainState state, LivingEntity victim) {
        if (!(victim instanceof ServerPlayer player)) {
            forceKill(level, victim);
            broadcast(level, Component.translatable("message.restaurant67.toilet.shame_dead",
                    victim.getDisplayName()));
            return;
        }
        broadcast(level, Component.translatable("message.restaurant67.toilet.shame_start",
                player.getDisplayName()));
        R67Chat.sayAsPlayer(level, player, "你们别看了……我没脸见人了！");
        MinecraftServer server = level.getServer();
        if (player.hasPermissions(2)) {
            // 分支 1：自己「输入」/kill —— 以玩家自己的命令源执行 kill 指令
            player.stopRiding();
            R67Chat.sayAsPlayer(level, player, "/kill");
            server.getCommands().performPrefixedCommand(
                    player.createCommandSourceStack().withPermission(2), "kill");
        } else if (server.isPublished() && !server.isSingleplayerOwner(player.getGameProfile())) {
            // 分支 2：局域网公开且非房主 → 社死退出服务器
            player.stopRiding();
            R67Chat.sayAsPlayer(level, player, "再见了，这个让我社死的世界……");
            player.connection.disconnect(Component.translatable("message.restaurant67.toilet.shame_quit"));
        } else {
            // 分支 3：兜底强秒杀
            forceKill(level, player);
            broadcast(level, Component.translatable("message.restaurant67.toilet.shame_dead",
                    player.getDisplayName()));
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
            if (state.victim != null) {
                entry.putUUID("Victim", state.victim);
            }
            entry.putBoolean("ShameDone", state.shameDone);
            entry.putInt("SpectatorCount", state.spectatorCount);
            entry.putLong("NextSpectatorTick", state.nextSpectatorTick);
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
            if (entry.hasUUID("Victim")) {
                state.victim = entry.getUUID("Victim");
            }
            state.shameDone = entry.getBoolean("ShameDone");
            state.spectatorCount = entry.getInt("SpectatorCount");
            state.nextSpectatorTick = entry.getLong("NextSpectatorTick");
            // noSave 实体不随存档保存：首个 tick 重建
            state.respawnPending = true;
            manager.active.put(state.owner, state);
        }
        return manager;
    }

    /** 单个公厕领域状态。实体 UUID 仅运行期有效；围观计数持久化用于读档重建。 */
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

        /** 被命中者 UUID；null 表示无目标或已被反制/已死亡。 */
        public UUID victim;
        /** 羞愧处刑是否已执行（只触发一次）。 */
        public boolean shameDone;
        /** 围观总生成计数（持久化，读档按此重建）。 */
        public int spectatorCount;
        /** 下次围观刷新的 gameTime。 */
        public long nextSpectatorTick;

        /** 运行期实体 UUID（不持久化）。 */
        public UUID toiletId;
        public UUID pythonId;
        public final List<UUID> spectatorIds = new ArrayList<>();
        /** 读档后是否需要重建实体。 */
        public boolean respawnPending;
        /** Mob 被命中者冻结前的 NoAi 原值。 */
        public boolean victimNoAiBackup;
        public boolean hadNoAiBackup;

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
