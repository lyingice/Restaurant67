package com.restaurant67.forge.tyrancy;

import com.restaurant67.forge.R67Chat;
import com.restaurant67.forge.R67Sounds;
import com.restaurant67.forge.SealedRegions;
import com.restaurant67.forge.SureHitNeutralizer;
import com.restaurant67.forge.intestine.IntestineManager;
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
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * 横行霸道领域数据（SavedData，owner-keyed，参考 station/StationManager）。
 *
 * <p>统一存于主世界数据槽，跨维度共享。deploy 展开（封闭半径16 注册 SealedRegions type=tyranny，
 * 开放半径×2 无结界），必中作用于自身：速度提升（先查 SureHitNeutralizer）。
 * 存续 60 秒；老板死亡/离线/换维度即溃散（肠道与附身期间的合法维度转移除外）。
 * 溃散还原速度效果，若该 owner 在肠道则强制 exitBody + 还原视角。
 *
 * <p>蚁人化：deploy 时选取宿主（视线拾取或 8 格内最近非玩家生物），
 * 有宿主则 enterBody + 进入肠道视角，无宿主仅保留加速不进入。
 * 1.20.1 没有 Attributes.SCALE，不强行做 render 缩放，以肠道「1 格 = 4 格」的
 * 相对缩小表现代替，并在状态中记录 antMan 标记；collapse 时清除标记并 exitBody。
 */
public final class TyrannyDomainManager extends SavedData {

    private static final String DATA_NAME = "restaurant67_tyranny";

    /** 封闭式半径（格）；开放式 = ×2。 */
    public static final int CLOSED_RADIUS = 16;
    /** 领域存续（tick），1200 = 60 秒。 */
    public static final long DURATION_TICKS = 1200L;
    /** 溃散后物品冷却（tick），1200 = 60 秒。 */
    public static final int COOLDOWN_TICKS = 1200;
    /** 速度提升等级（amplifier 1 = 速度 II）。 */
    public static final int SPEED_AMPLIFIER = 1;
    /** 蚁人化宿主搜索半径（格）。 */
    public static final double HOST_RANGE = 8.0D;

    /** owner UUID -> 领域。每个玩家同一时间至多一个。 */
    private final Map<UUID, DomainState> active = new HashMap<>();

    public TyrannyDomainManager() {
    }

    /** 取（或创建）领域数据；统一存于主世界，跨维度共享。 */
    public static TyrannyDomainManager get(ServerLevel level) {
        return get(level.getServer());
    }

    public static TyrannyDomainManager get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(
                TyrannyDomainManager::load, TyrannyDomainManager::new, DATA_NAME);
    }

    /** 供 DomainClash 汇总：当前活跃领域 owner 快照。 */
    public java.util.Set<UUID> activeOwners() {
        return new java.util.HashSet<>(active.keySet());
    }

    /** 供 DomainClash：该 owner 领域的对抗快照（完整度 = 剩余时间比例）。 */
    public com.restaurant67.forge.DomainClash.Snapshot snapshot(ServerLevel level, UUID owner) {
        DomainState s = active.get(owner);
        if (s == null) {
            return null;
        }
        long now = level.getGameTime();
        long start = s.endTick - DURATION_TICKS;
        long total = Math.max(1L, s.endTick - start);
        long left = Math.max(0L, s.endTick - now);
        return new com.restaurant67.forge.DomainClash.Snapshot(
                owner, s.ox, s.oy, s.oz, s.radius, (double) left / (double) total, s.open);
    }

    public boolean hasActive(UUID owner) {
        return active.containsKey(owner);
    }

    /**
     * 目标是否在该 owner 的领域球内（维度一致 + 球面距离判定）。
     *
     * <p>「进入体内」只对领域内的目标生效。
     */
    public boolean isInsideDomain(ServerPlayer owner, Entity target) {
        DomainState state = active.get(owner.getUUID());
        if (state == null || target.level() != owner.level()) {
            return false;
        }
        if (!state.originDimension.equals(target.level().dimension().location().toString())) {
            return false;
        }
        double dx = target.getX() - state.ox;
        double dy = target.getY() - state.oy;
        double dz = target.getZ() - state.oz;
        return dx * dx + dy * dy + dz * dz <= (double) state.radius * state.radius;
    }

    /**
     * 展开横行霸道领域。
     *
     * @param open true=开放式（半径×2，无结界）；false=封闭式（半径16，注册 SealedRegions）
     * @return false 表示已有活跃领域
     */
    public boolean deploy(ServerPlayer owner, boolean open) {
        MinecraftServer server = owner.getServer();
        if (server == null || hasActive(owner.getUUID())) {
            return false;
        }
        ServerLevel origin = owner.serverLevel();
        long now = server.overworld().getGameTime();
        int radius = open ? CLOSED_RADIUS * 2 : CLOSED_RADIUS;
        // 展开只负责立领域；进入体内改由「站到目标背后 2 格内右键」手动触发
        DomainState state = new DomainState(owner.getUUID(),
                origin.dimension().location().toString(),
                owner.getX(), owner.getY(), owner.getZ(),
                open, radius, now + DURATION_TICKS);

        // 必中作用于自身：速度提升，施加前查中和与领域对撞压制
        if (!com.restaurant67.forge.DomainClash.isSuppressed(origin, owner.getUUID())
                && !SureHitNeutralizer.isNeutralized(origin, owner)) {
            owner.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED,
                    (int) DURATION_TICKS, SPEED_AMPLIFIER, false, true));
            state.speedApplied = true;
        } else {
            owner.displayClientMessage(
                    Component.translatable("message.restaurant67.tyranny.neutralized"), true);
        }

        // 封闭式注册结界球（lead 的 DomainProtectionEvents 已接线保护）
        if (!open) {
            SealedRegions.addSphere(origin, state.owner, "tyranny",
                    state.ox, state.oy, state.oz, radius, now, state.endTick);
        }
        active.put(state.owner, state);
        setDirty();
        origin.playSound(null, state.ox, state.oy, state.oz,
                R67Sounds.DOMAIN_OPEN.get(), SoundSource.PLAYERS, 0.9F, 0.8F);
        R67Chat.sayAsPlayer(origin, owner, "横行霸道！在我的领域里，我就是规矩。");
        owner.displayClientMessage(Component.translatable(open
                ? "message.restaurant67.tyranny.domain_open"
                : "message.restaurant67.tyranny.domain_closed"), true);

        return true;
    }

    /** 服务端每 tick 驱动：到期/老板死亡/离线/换维度即溃散。 */
    public void tick(MinecraftServer server) {
        if (active.isEmpty()) {
            return;
        }
        long now = server.overworld().getGameTime();
        IntestineManager intestine = IntestineManager.get(server.overworld());
        for (DomainState state : new ArrayList<>(active.values())) {
            ServerPlayer owner = server.getPlayerList().getPlayer(state.owner);
            if (owner == null || owner.isDeadOrDying()) {
                collapse(server, state, "message.restaurant67.tyranny.owner_gone");
                continue;
            }
            if (now >= state.endTick) {
                collapse(server, state, "message.restaurant67.tyranny.expired");
                continue;
            }
            // 换维度即溃散；进入肠道/附身宿主维度的合法转移除外（有肠道绑定即豁免）
            if (!intestine.isInIntestine(owner)
                    && !owner.serverLevel().dimension().location().toString().equals(state.originDimension)) {
                collapse(server, state, "message.restaurant67.tyranny.owner_gone");
            }
        }
    }

    /** 服务端每 tick 末尾统一驱动。 */
    public static void tickAll(MinecraftServer server) {
        if (!server.isRunning()) {
            return;
        }
        get(server).tick(server);
    }

    /** 按 owner 立即溃散；无活跃领域返回 false。 */
    public boolean collapseOwner(MinecraftServer server, UUID owner, String reasonKey) {
        DomainState state = active.get(owner);
        if (state == null) {
            return false;
        }
        collapse(server, state, reasonKey);
        return true;
    }

    /**
     * 领域溃散：移除结界、还原速度效果、还原视角/GameType，
     * 若 owner 在肠道则强制 exitBody（传回宿主位置）。
     */
    public void collapse(MinecraftServer server, DomainState state, String reasonKey) {
        if (active.remove(state.owner) == null) {
            return;
        }
        ServerLevel origin = levelByKey(server, state.originDimension);
        // 先移除封闭球，再传送回归，避免拦截
        SealedRegions.removeSphere(origin, state.owner, "tyranny");
        ServerPlayer owner = server.getPlayerList().getPlayer(state.owner);
        if (owner != null) {
            if (state.speedApplied) {
                owner.removeEffect(MobEffects.MOVEMENT_SPEED);
            }
            // 还原蚁人化标记；1.20.1 无 SCALE 属性，肠道相对缩小的表现随 exitBody 一并结束
            state.antMan = false;
            state.hostId = null;
            // 还原视角/GameType，若在肠道则强制 exitBody
            TyrannyViewManager.onCollapse(server, owner);
            owner.displayClientMessage(Component.translatable(reasonKey), true);
            owner.getCooldowns().addCooldown(TyrannyRegistry.TYRANNY_TALISMAN.get(), COOLDOWN_TICKS);
        }
        origin.playSound(null, state.ox, state.oy, state.oz,
                R67Sounds.DOMAIN_CLOSE.get(), SoundSource.PLAYERS, 0.8F, 0.9F);
        setDirty();
    }

    private static ServerLevel levelByKey(MinecraftServer server, String dimension) {
        ServerLevel level = server.getLevel(ResourceKey.create(
                Registries.DIMENSION, new ResourceLocation(dimension)));
        return level != null ? level : server.overworld();
    }

    // ------------------------------------------------------------------
    // 持久化（视角态为运行期数据，不入库）
    // ------------------------------------------------------------------

    @Override
    public CompoundTag save(CompoundTag tag) {
        ListTag list = new ListTag();
        for (DomainState state : active.values()) {
            CompoundTag nbt = new CompoundTag();
            nbt.putUUID("Owner", state.owner);
            nbt.putString("Dim", state.originDimension);
            nbt.putDouble("X", state.ox);
            nbt.putDouble("Y", state.oy);
            nbt.putDouble("Z", state.oz);
            nbt.putBoolean("Open", state.open);
            nbt.putInt("Radius", state.radius);
            nbt.putLong("End", state.endTick);
            nbt.putBoolean("Speed", state.speedApplied);
            nbt.putBoolean("AntMan", state.antMan);
            if (state.hostId != null) {
                nbt.putUUID("Host", state.hostId);
            }
            list.add(nbt);
        }
        tag.put("Domains", list);
        return tag;
    }

    public static TyrannyDomainManager load(CompoundTag tag) {
        TyrannyDomainManager manager = new TyrannyDomainManager();
        ListTag list = tag.getList("Domains", Tag.TAG_COMPOUND);
        for (int i = 0; i < list.size(); i++) {
            CompoundTag nbt = list.getCompound(i);
            DomainState state = new DomainState(nbt.getUUID("Owner"), nbt.getString("Dim"),
                    nbt.getDouble("X"), nbt.getDouble("Y"), nbt.getDouble("Z"),
                    nbt.getBoolean("Open"), nbt.getInt("Radius"), nbt.getLong("End"));
            state.speedApplied = nbt.getBoolean("Speed");
            state.antMan = nbt.getBoolean("AntMan");
            if (nbt.hasUUID("Host")) {
                state.hostId = nbt.getUUID("Host");
            }
            manager.active.put(state.owner, state);
        }
        return manager;
    }

    /** 单个横行霸道领域的运行期状态。 */
    public static final class DomainState {
        final UUID owner;
        final String originDimension;
        final double ox;
        final double oy;
        final double oz;
        final boolean open;
        final int radius;
        final long endTick;
        boolean speedApplied;
        /** 蚁人化标记：已通过肠道相对缩小进入宿主体内（1.20.1 无 SCALE，仅作状态记录）。 */
        boolean antMan;
        /** 蚁人化宿主 UUID；无宿主为 null。 */
        UUID hostId;

        DomainState(UUID owner, String originDimension, double ox, double oy, double oz,
                    boolean open, int radius, long endTick) {
            this.owner = owner;
            this.originDimension = originDimension;
            this.ox = ox;
            this.oy = oy;
            this.oz = oz;
            this.open = open;
            this.radius = radius;
            this.endTick = endTick;
        }
    }
}
