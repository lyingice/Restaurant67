package com.restaurant67.neoforge.station;

import com.restaurant67.common.R67Constants;
import com.restaurant67.neoforge.R67Chat;
import com.restaurant67.neoforge.R67Sounds;
import com.restaurant67.neoforge.SealedRegions;
import com.restaurant67.neoforge.SureHitNeutralizer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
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
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.portal.DimensionTransition;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * 饥饿站台数据与运行期控制（EXPANSION §D）。
 *
 * <p>采用独立站台 pocket 维度 {@code restaurant67:station}（虚空世界）：
 * deploy 时在站台维度分配区域并程序化生成垂直圆柱塔楼（{@link StationTower}），
 * 捕获展开处附近的实体随机分配楼层并传送进去；食物平台实体沿中央竖井逐层下降，
 * 玩家右键平台取食，上层先吃、下层吃剩。领域溃散时所有捕获者传回主世界原位、塔楼清理。
 *
 * <p>数据统一存于主世界 SavedData（owner-keyed，参考 SimpleDomainManager），
 * 跨维度共享同一份状态。主世界展开处生成圆柱标记结界并注册 {@link SealedRegions}（type=station）。
 *
 * <p>暴露 {@link #teleportToFloor(ServerPlayer, int)} 与 {@link #stealFoodFromAbove(ServerPlayer)}
 * 供 sorcery 模块联动。
 */
public final class StationManager extends SavedData {

    private static final String DATA_NAME = "restaurant67_stations";
    private static final String TAG_STATIONS = "Stations";
    private static final String TAG_NEXT_REGION = "NextRegion";
    private static final String TAG_PENDING = "PendingReturns";

    /** 站台维度键。 */
    public static final ResourceKey<Level> STATION_DIM = ResourceKey.create(
            Registries.DIMENSION, ResourceLocation.fromNamespaceAndPath(R67Constants.MOD_ID, "station"));

    /** 捕获半径（格）。 */
    public static final int CAPTURE_RADIUS = 16;
    /** 领域持续时间（tick），2400 = 120 秒。 */
    public static final long DURATION_TICKS = 2400L;
    /** 物品冷却（tick），1200 = 60 秒。 */
    public static final int COOLDOWN_TICKS = 1200;
    /** 平台每隔 T 秒下降一层：200 tick = 10 秒。 */
    public static final long DESCENT_INTERVAL_TICKS = 200L;
    /** 平台满载食物份数。 */
    public static final int FOOD_CAPACITY = 24;
    /** 一次「上层食物传送」最多搬运份数。 */
    public static final int STEAL_BATCH = 3;
    /** 客户端状态同步间隔（tick）。 */
    private static final long SYNC_INTERVAL = 40L;

    /** 平台可选食物（原版简单食物，无 NBT，便于按 id+count 持久化）。 */
    private static final Item[] FOOD_POOL = {
            Items.BREAD, Items.COOKED_BEEF, Items.COOKED_PORKCHOP,
            Items.BAKED_POTATO, Items.APPLE, Items.COOKED_CHICKEN,
            Items.COOKED_MUTTON, Items.COOKIE
    };

    /** owner UUID -> 站台。每个玩家同一时间至多一个。 */
    private final Map<UUID, StationState> active = new HashMap<>();
    /** 下一个可用区域序号（持久化，避免塔楼重叠）。 */
    private int nextRegionIndex;
    /** 溃散时离线的捕获玩家 -> 回归坐标，登录时补传送。 */
    private final Map<UUID, ReturnPos> pendingReturns = new HashMap<>();
    /** 上次同步 gameTime。 */
    private long lastSyncTick;

    public StationManager() {
    }

    /** 取（或创建）站台数据；统一存于主世界，跨维度共享。 */
    public static StationManager get(ServerLevel level) {
        return get(level.getServer());
    }

    public static StationManager get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(
                new SavedData.Factory<>(StationManager::new, StationManager::load, null), DATA_NAME);
    }

    /** 站台维度；dimension JSON 缺失时返回 null。 */
    public static ServerLevel stationLevel(MinecraftServer server) {
        return server.getLevel(STATION_DIM);
    }

    public boolean hasActive(UUID owner) {
        return active.containsKey(owner);
    }

    /** 跨维度判定 owner 是否已有活跃站台。 */
    public static boolean hasActiveGlobal(MinecraftServer server, UUID owner) {
        return get(server).hasActive(owner);
    }

    /**
     * 展开饥饿站台：生成塔楼、捕获并传送附近实体、建立主世界标记结界。
     *
     * @return false 表示已有活跃站台或站台维度不可用
     */
    public boolean deploy(ServerPlayer owner) {
        MinecraftServer server = owner.getServer();
        if (server == null || hasActive(owner.getUUID())) {
            return false;
        }
        ServerLevel station = stationLevel(server);
        if (station == null) {
            owner.displayClientMessage(Component.translatable("message.restaurant67.station.no_dimension"), true);
            return false;
        }
        ServerLevel origin = owner.serverLevel();
        long now = server.overworld().getGameTime();
        int region = nextRegionIndex++;
        int baseX = region * StationTower.REGION_SPACING;
        int baseZ = 0;

        StationState state = new StationState(owner.getUUID(),
                origin.dimension().location().toString(),
                owner.getX(), owner.getY(), owner.getZ(), owner.getYRot(), owner.getXRot(),
                region, baseX, baseZ, now, now + DURATION_TICKS);
        state.nextDescentTick = now + DESCENT_INTERVAL_TICKS;
        state.platformFloor = StationTower.FLOORS - 1;
        refillFood(state, station);

        // 先生成塔楼与平台
        StationTower.buildTower(station, baseX, baseZ);
        spawnPlatform(station, state);

        // 捕获展开处附近实体：必中捕获前先查 SureHitNeutralizer
        AABB area = new AABB(state.ox - CAPTURE_RADIUS, state.oy - CAPTURE_RADIUS, state.oz - CAPTURE_RADIUS,
                state.ox + CAPTURE_RADIUS, state.oy + CAPTURE_RADIUS, state.oz + CAPTURE_RADIUS);
        for (LivingEntity entity : origin.getEntitiesOfClass(LivingEntity.class, area)) {
            if (entity.isDeadOrDying() || entity.isSpectator()) {
                continue;
            }
            double dx = entity.getX() - state.ox;
            double dy = entity.getY() - state.oy;
            double dz = entity.getZ() - state.oz;
            if (dx * dx + dy * dy + dz * dz > (double) CAPTURE_RADIUS * CAPTURE_RADIUS) {
                continue;
            }
            // 必中反制：简易领域/落花之情可中和本次捕获
            if (SureHitNeutralizer.isNeutralized(origin, entity)) {
                continue;
            }
            captureEntity(station, state, entity);
        }

        // 捕获传送完成后再建立标记结界与封闭球，避免拦截自身传送
        StationTower.buildMarker(origin, state.ox, state.oy, state.oz);
        SealedRegions.addSphere(origin, state.owner, "station",
                state.ox, state.oy + StationTower.MARKER_HEIGHT / 2.0D, state.oz, CAPTURE_RADIUS,
                state.startTick, state.endTick);

        active.put(state.owner, state);
        setDirty();
        origin.playSound(null, state.ox, state.oy, state.oz,
                R67Sounds.DOMAIN_OPEN.get(), SoundSource.PLAYERS, 0.9F, 0.8F);
        R67Chat.sayAsPlayer(origin, owner, "欢迎来到饥饿站台，食物从天而降，上层先吃，下层吃剩。");
        syncAll(server);
        return true;
    }

    /** 捕获单个实体：记录原位、随机分配楼层并传送进站台。 */
    private void captureEntity(ServerLevel station, StationState state, LivingEntity entity) {
        int floor = station.random.nextInt(StationTower.FLOORS);
        Captured record = new Captured(entity.getUUID(),
                entity.level().dimension().location().toString(),
                entity.getX(), entity.getY(), entity.getZ(), entity.getYRot(), entity.getXRot(),
                floor, entity instanceof ServerPlayer);
        double[] pos = standingPos(state, floor, entity.getUUID());
        boolean moved;
        if (entity instanceof ServerPlayer player) {
            player.teleportTo(station, pos[0], pos[1], pos[2], entity.getYRot(), entity.getXRot());
            player.displayClientMessage(Component.translatable(
                    "message.restaurant67.station.assigned", floor + 1), true);
            moved = true;
        } else {
            Entity result = entity.changeDimension(new DimensionTransition(station,
                    new Vec3(pos[0], pos[1], pos[2]), Vec3.ZERO,
                    entity.getYRot(), entity.getXRot(), DimensionTransition.DO_NOTHING));
            if (result != null) {
                result.setPos(pos[0], pos[1], pos[2]);
                result.setDeltaMovement(Vec3.ZERO);
                moved = true;
            } else {
                moved = false;
            }
        }
        if (moved) {
            state.captured.put(record.id, record);
        }
    }

    /** 某层环状走道上的站立坐标（角度按 UUID 稳定分布）。 */
    private static double[] standingPos(StationState state, int floor, UUID id) {
        double angle = (id.hashCode() & 0x7fffffff) % 360 * (Math.PI / 180.0D);
        double mid = (StationTower.HOLE_RADIUS + StationTower.OUTER_RADIUS) / 2.0D;
        double x = state.baseX + 0.5D + mid * Math.cos(angle);
        double z = state.baseZ + 0.5D + mid * Math.sin(angle);
        return new double[]{x, StationTower.standY(floor), z};
    }

    /** 生成/重建食物平台实体并同步显示数据。 */
    private void spawnPlatform(ServerLevel station, StationState state) {
        FoodPlatformEntity platform = StationRegistries.FOOD_PLATFORM.get().create(station);
        if (platform == null) {
            return;
        }
        platform.setStationOwner(state.owner);
        double y = StationTower.standY(state.platformFloor);
        platform.setPos(state.baseX + 0.5D, y, state.baseZ + 0.5D);
        syncPlatformData(platform, state);
        if (station.addFreshEntity(platform)) {
            state.platformId = platform.getUUID();
        }
    }

    /** 把食物数量/楼层/展示食物同步到平台实体（客户端渲染用）。 */
    private void syncPlatformData(FoodPlatformEntity platform, StationState state) {
        platform.setFoodCount(state.food.size());
        platform.setPlatformFloor(state.platformFloor);
        platform.setDisplayFood(state.food.isEmpty() ? ItemStack.EMPTY : state.food.get(0));
    }

    /** 补充平台食物到满载。 */
    private void refillFood(StationState state, ServerLevel station) {
        state.food.clear();
        for (int i = 0; i < FOOD_CAPACITY; i++) {
            Item item = FOOD_POOL[station.random.nextInt(FOOD_POOL.length)];
            state.food.add(new ItemStack(item, 1));
        }
    }

    /** 服务端每 tick 驱动：到期/老板消失溃散、平台下降、捕获校验、定时同步。 */
    public void tick(MinecraftServer server) {
        if (active.isEmpty()) {
            return;
        }
        ServerLevel station = stationLevel(server);
        if (station == null) {
            return;
        }
        long now = server.overworld().getGameTime();
        boolean changed = false;
        for (StationState state : new ArrayList<>(active.values())) {
            ServerPlayer owner = server.getPlayerList().getPlayer(state.owner);
            if (now >= state.endTick || owner == null || owner.isDeadOrDying()) {
                collapse(server, state, now >= state.endTick
                        ? "message.restaurant67.station.expired"
                        : "message.restaurant67.station.owner_gone");
                changed = true;
                continue;
            }
            // 平台丢失（区块重载等）时重建
            Entity existing = state.platformId == null ? null : station.getEntity(state.platformId);
            FoodPlatformEntity platform;
            if (existing instanceof FoodPlatformEntity fp && !fp.isRemoved()) {
                platform = fp;
            } else {
                spawnPlatform(station, state);
                existing = state.platformId == null ? null : station.getEntity(state.platformId);
                platform = existing instanceof FoodPlatformEntity fp ? fp : null;
                changed = true;
            }
            // 逐层下降；到底重置并补充食物
            if (now >= state.nextDescentTick) {
                state.platformFloor--;
                if (state.platformFloor < 0) {
                    state.platformFloor = StationTower.FLOORS - 1;
                    refillFood(state, station);
                }
                state.nextDescentTick = now + DESCENT_INTERVAL_TICKS;
                if (platform != null) {
                    platform.setPos(state.baseX + 0.5D,
                            StationTower.standY(state.platformFloor), state.baseZ + 0.5D);
                    syncPlatformData(platform, state);
                }
                changed = true;
            }
            // 捕获校验：死亡/移除/离开站台维度的记录清理
            Iterator<Captured> it = state.captured.values().iterator();
            while (it.hasNext()) {
                Captured record = it.next();
                Entity entity = station.getEntity(record.id);
                if (entity == null) {
                    continue; // 区块未加载，保留记录
                }
                if (entity.isRemoved() || (entity instanceof LivingEntity le && le.isDeadOrDying())
                        || entity.level() != station) {
                    it.remove();
                    changed = true;
                }
            }
        }
        if (changed) {
            setDirty();
        }
        if (now - lastSyncTick >= SYNC_INTERVAL) {
            lastSyncTick = now;
            syncAll(server);
        }
    }

    /** 服务端每 tick 末尾统一驱动。 */
    public static void tickAll(MinecraftServer server) {
        if (!server.isRunning()) {
            return;
        }
        get(server).tick(server);
    }

    /**
     * 领域溃散：捕获者传回原位、清理塔楼/平台/标记结界、移除封闭球。
     */
    public void collapse(MinecraftServer server, StationState state, String reasonKey) {
        if (active.remove(state.owner) == null) {
            return;
        }
        ServerLevel station = stationLevel(server);
        ServerLevel origin = levelByKey(server, state.originDimension);
        // 先移除封闭球与标记结界，再传送回归，避免拦截
        SealedRegions.removeSphere(origin, state.owner, "station");
        StationTower.clearMarker(origin, state.ox, state.oy, state.oz);

        for (Captured record : state.captured.values()) {
            returnEntity(server, record);
        }
        // 丢弃平台
        if (station != null && state.platformId != null) {
            Entity platform = station.getEntity(state.platformId);
            if (platform != null) {
                platform.discard();
            }
        }
        // 清理塔楼
        if (station != null) {
            StationTower.clearTower(station, state.baseX, state.baseZ);
        }
        origin.playSound(null, state.ox, state.oy, state.oz,
                R67Sounds.DOMAIN_CLOSE.get(), SoundSource.PLAYERS, 0.8F, 0.9F);
        ServerPlayer owner = server.getPlayerList().getPlayer(state.owner);
        if (owner != null) {
            owner.displayClientMessage(Component.translatable(reasonKey), true);
            owner.getCooldowns().addCooldown(StationRegistries.STATION_TALISMAN.get(), COOLDOWN_TICKS);
        }
        setDirty();
        syncAll(server);
    }

    /** 按 owner 立即溃散（DEV 指令用）。 */
    public boolean collapseOwner(MinecraftServer server, UUID owner) {
        StationState state = active.get(owner);
        if (state == null) {
            return false;
        }
        collapse(server, state, "message.restaurant67.station.collapsed");
        return true;
    }

    /** 把单个捕获实体传回原位；玩家离线则记入待回归表。 */
    private void returnEntity(MinecraftServer server, Captured record) {
        ServerLevel dest = levelByKey(server, record.originDimension);
        if (record.isPlayer) {
            ServerPlayer player = server.getPlayerList().getPlayer(record.id);
            if (player == null) {
                pendingReturns.put(record.id, new ReturnPos(record.originDimension,
                        record.x, record.y, record.z, record.yaw, record.pitch));
                return;
            }
            player.teleportTo(dest, record.x, record.y, record.z, record.yaw, record.pitch);
            player.displayClientMessage(Component.translatable("message.restaurant67.station.returned"), true);
        } else {
            Entity entity = findEntity(server, record.id);
            if (entity != null && !entity.isRemoved()) {
                Entity result = entity.changeDimension(new DimensionTransition(dest,
                        new Vec3(record.x, record.y, record.z), Vec3.ZERO,
                        record.yaw, record.pitch, DimensionTransition.DO_NOTHING));
                if (result != null) {
                    result.setPos(record.x, record.y, record.z);
                    result.setDeltaMovement(Vec3.ZERO);
                }
            }
        }
    }

    /** 玩家登录：补传送溃散时离线的捕获者，并下发站台状态。 */
    public void handleLogin(ServerPlayer player) {
        ReturnPos pending = pendingReturns.remove(player.getUUID());
        if (pending != null && player.level().dimension() == STATION_DIM) {
            ServerLevel dest = levelByKey(player.getServer(), pending.dimension);
            player.teleportTo(dest, pending.x, pending.y, pending.z, pending.yaw, pending.pitch);
            setDirty();
        }
        StationNetwork.syncTo(player);
    }

    /**
     * 玩家右键平台取食：取走一份食物，上层先吃（平台从顶层下降）。
     *
     * @return true 表示成功取食
     */
    public boolean takeFood(ServerPlayer player, UUID stationOwner) {
        StationState state = active.get(stationOwner);
        if (state == null || !(player.level() instanceof ServerLevel station)) {
            return false;
        }
        if (!state.captured.containsKey(player.getUUID()) && !state.owner.equals(player.getUUID())) {
            return false;
        }
        if (state.food.isEmpty()) {
            player.displayClientMessage(Component.translatable("message.restaurant67.station.empty"), true);
            return false;
        }
        ItemStack taken = state.food.remove(0);
        giveFood(player, taken);
        Entity platform = state.platformId == null ? null : station.getEntity(state.platformId);
        if (platform instanceof FoodPlatformEntity fp) {
            syncPlatformData(fp, state);
        }
        player.displayClientMessage(Component.translatable(
                "message.restaurant67.station.taken", taken.getHoverName()), true);
        setDirty();
        return true;
    }

    /**
     * sorcery 联动 API：把站台内的玩家传送到指定楼层。
     *
     * @param floor 目标楼层（0 为底层，FLOORS-1 为顶层）
     * @return true 表示传送成功
     */
    public boolean teleportToFloor(ServerPlayer player, int floor) {
        StationState state = findStateFor(player.getUUID());
        if (state == null || floor < 0 || floor >= StationTower.FLOORS) {
            return false;
        }
        ServerLevel station = stationLevel(player.getServer());
        if (station == null) {
            return false;
        }
        Captured record = state.captured.get(player.getUUID());
        double[] pos = standingPos(state, floor, player.getUUID());
        player.teleportTo(station, pos[0], pos[1], pos[2], player.getYRot(), player.getXRot());
        if (record != null) {
            record.floor = floor;
        }
        player.displayClientMessage(Component.translatable(
                "message.restaurant67.station.floor_tp", floor + 1), true);
        setDirty();
        StationNetwork.syncTo(player);
        return true;
    }

    /**
     * sorcery 联动 API：把上层平台的食物传送过来。
     *
     * <p>仅当平台当前楼层高于玩家所在楼层且有食物时生效，最多搬运 {@link #STEAL_BATCH} 份。
     *
     * @return 实际搬运的食物份数（0 表示无上层食物）
     */
    public int stealFoodFromAbove(ServerPlayer player) {
        StationState state = findStateFor(player.getUUID());
        if (state == null) {
            return 0;
        }
        Captured record = state.captured.get(player.getUUID());
        int playerFloor = record != null ? record.floor : 0;
        if (state.platformFloor <= playerFloor || state.food.isEmpty()) {
            player.displayClientMessage(Component.translatable("message.restaurant67.station.steal_none"), true);
            return 0;
        }
        int taken = 0;
        while (taken < STEAL_BATCH && !state.food.isEmpty()) {
            giveFood(player, state.food.remove(0));
            taken++;
        }
        ServerLevel station = stationLevel(player.getServer());
        if (station != null) {
            Entity platform = state.platformId == null ? null : station.getEntity(state.platformId);
            if (platform instanceof FoodPlatformEntity fp) {
                syncPlatformData(fp, state);
            }
        }
        player.displayClientMessage(Component.translatable(
                "message.restaurant67.station.steal_ok", taken), true);
        setDirty();
        return taken;
    }

    /** 查找捕获了该玩家的站台。 */
    public StationState findStateFor(UUID playerId) {
        for (StationState state : active.values()) {
            if (state.captured.containsKey(playerId)) {
                return state;
            }
        }
        return null;
    }

    /** 给玩家食物：进背包，满则掉落脚下。 */
    private static void giveFood(ServerPlayer player, ItemStack stack) {
        if (!player.getInventory().add(stack)) {
            player.spawnAtLocation(stack);
        }
    }

    /** 跨维度按 UUID 查找实体。 */
    private static Entity findEntity(MinecraftServer server, UUID id) {
        for (ServerLevel level : server.getAllLevels()) {
            Entity entity = level.getEntity(id);
            if (entity != null) {
                return entity;
            }
        }
        return null;
    }

    /** 按维度字符串取 ServerLevel，缺失时退回主世界。 */
    private static ServerLevel levelByKey(MinecraftServer server, String dimension) {
        ServerLevel level = server.getLevel(ResourceKey.create(
                Registries.DIMENSION, ResourceLocation.parse(dimension)));
        return level != null ? level : server.overworld();
    }

    /** 向所有站台内玩家下发状态。 */
    private void syncAll(MinecraftServer server) {
        ServerLevel station = stationLevel(server);
        if (station != null) {
            StationNetwork.syncDimension(station);
        }
    }

    // ---- 持久化 ----

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        tag.putInt(TAG_NEXT_REGION, nextRegionIndex);
        ListTag list = new ListTag();
        for (StationState state : active.values()) {
            CompoundTag entry = new CompoundTag();
            entry.putUUID("Owner", state.owner);
            entry.putString("OriginDim", state.originDimension);
            entry.putDouble("OX", state.ox);
            entry.putDouble("OY", state.oy);
            entry.putDouble("OZ", state.oz);
            entry.putFloat("OYaw", state.oyaw);
            entry.putFloat("OPitch", state.opitch);
            entry.putInt("Region", state.regionIndex);
            entry.putInt("BaseX", state.baseX);
            entry.putInt("BaseZ", state.baseZ);
            entry.putLong("StartTick", state.startTick);
            entry.putLong("EndTick", state.endTick);
            entry.putLong("NextDescent", state.nextDescentTick);
            entry.putInt("PlatformFloor", state.platformFloor);
            // 食物按 id+count 持久化（原版简单食物，无 NBT）
            ListTag food = new ListTag();
            for (ItemStack stack : state.food) {
                CompoundTag f = new CompoundTag();
                f.putString("Id", BuiltInRegistries.ITEM.getKey(stack.getItem()).toString());
                f.putInt("Count", stack.getCount());
                food.add(f);
            }
            entry.put("Food", food);
            ListTag captured = new ListTag();
            for (Captured record : state.captured.values()) {
                CompoundTag c = new CompoundTag();
                c.putUUID("Id", record.id);
                c.putString("Dim", record.originDimension);
                c.putDouble("X", record.x);
                c.putDouble("Y", record.y);
                c.putDouble("Z", record.z);
                c.putFloat("Yaw", record.yaw);
                c.putFloat("Pitch", record.pitch);
                c.putInt("Floor", record.floor);
                c.putBoolean("Player", record.isPlayer);
                captured.add(c);
            }
            entry.put("Captured", captured);
            list.add(entry);
        }
        tag.put(TAG_STATIONS, list);
        ListTag pending = new ListTag();
        for (Map.Entry<UUID, ReturnPos> e : pendingReturns.entrySet()) {
            CompoundTag p = new CompoundTag();
            p.putUUID("Id", e.getKey());
            ReturnPos pos = e.getValue();
            p.putString("Dim", pos.dimension);
            p.putDouble("X", pos.x);
            p.putDouble("Y", pos.y);
            p.putDouble("Z", pos.z);
            p.putFloat("Yaw", pos.yaw);
            p.putFloat("Pitch", pos.pitch);
            pending.add(p);
        }
        tag.put(TAG_PENDING, pending);
        return tag;
    }

    public static StationManager load(CompoundTag tag, HolderLookup.Provider registries) {
        StationManager manager = new StationManager();
        manager.nextRegionIndex = tag.getInt(TAG_NEXT_REGION);
        ListTag list = tag.getList(TAG_STATIONS, Tag.TAG_COMPOUND);
        for (int i = 0; i < list.size(); i++) {
            CompoundTag entry = list.getCompound(i);
            StationState state = new StationState(entry.getUUID("Owner"),
                    entry.getString("OriginDim"),
                    entry.getDouble("OX"), entry.getDouble("OY"), entry.getDouble("OZ"),
                    entry.getFloat("OYaw"), entry.getFloat("OPitch"),
                    entry.getInt("Region"), entry.getInt("BaseX"), entry.getInt("BaseZ"),
                    entry.getLong("StartTick"), entry.getLong("EndTick"));
            state.nextDescentTick = entry.getLong("NextDescent");
            state.platformFloor = entry.getInt("PlatformFloor");
            ListTag food = entry.getList("Food", Tag.TAG_COMPOUND);
            for (int j = 0; j < food.size(); j++) {
                CompoundTag f = food.getCompound(j);
                Item item = BuiltInRegistries.ITEM.get(ResourceLocation.parse(f.getString("Id")));
                state.food.add(new ItemStack(item, Math.max(1, f.getInt("Count"))));
            }
            ListTag captured = entry.getList("Captured", Tag.TAG_COMPOUND);
            for (int j = 0; j < captured.size(); j++) {
                CompoundTag c = captured.getCompound(j);
                Captured record = new Captured(c.getUUID("Id"), c.getString("Dim"),
                        c.getDouble("X"), c.getDouble("Y"), c.getDouble("Z"),
                        c.getFloat("Yaw"), c.getFloat("Pitch"),
                        c.getInt("Floor"), c.getBoolean("Player"));
                state.captured.put(record.id, record);
            }
            manager.active.put(state.owner, state);
        }
        ListTag pending = tag.getList(TAG_PENDING, Tag.TAG_COMPOUND);
        for (int i = 0; i < pending.size(); i++) {
            CompoundTag p = pending.getCompound(i);
            manager.pendingReturns.put(p.getUUID("Id"), new ReturnPos(p.getString("Dim"),
                    p.getDouble("X"), p.getDouble("Y"), p.getDouble("Z"),
                    p.getFloat("Yaw"), p.getFloat("Pitch")));
        }
        return manager;
    }

    /** 单个站台状态。 */
    public static final class StationState {
        public final UUID owner;
        public final String originDimension;
        public final double ox;
        public final double oy;
        public final double oz;
        public final float oyaw;
        public final float opitch;
        public final int regionIndex;
        public final int baseX;
        public final int baseZ;
        public final long startTick;
        public final long endTick;
        public long nextDescentTick;
        public int platformFloor;
        public final List<ItemStack> food = new ArrayList<>();
        public final Map<UUID, Captured> captured = new HashMap<>();
        /** 平台实体 UUID（运行期，读档后重建）。 */
        public UUID platformId;

        public StationState(UUID owner, String originDimension, double ox, double oy, double oz,
                            float oyaw, float opitch, int regionIndex, int baseX, int baseZ,
                            long startTick, long endTick) {
            this.owner = owner;
            this.originDimension = originDimension;
            this.ox = ox;
            this.oy = oy;
            this.oz = oz;
            this.oyaw = oyaw;
            this.opitch = opitch;
            this.regionIndex = regionIndex;
            this.baseX = baseX;
            this.baseZ = baseZ;
            this.startTick = startTick;
            this.endTick = endTick;
        }
    }

    /** 单个捕获实体的原位与楼层记录。 */
    public static final class Captured {
        public final UUID id;
        public final String originDimension;
        public final double x;
        public final double y;
        public final double z;
        public final float yaw;
        public final float pitch;
        public int floor;
        public final boolean isPlayer;

        public Captured(UUID id, String originDimension, double x, double y, double z,
                        float yaw, float pitch, int floor, boolean isPlayer) {
            this.id = id;
            this.originDimension = originDimension;
            this.x = x;
            this.y = y;
            this.z = z;
            this.yaw = yaw;
            this.pitch = pitch;
            this.floor = floor;
            this.isPlayer = isPlayer;
        }
    }

    /** 溃散时离线玩家的待回归坐标。 */
    private static final class ReturnPos {
        private final String dimension;
        private final double x;
        private final double y;
        private final double z;
        private final float yaw;
        private final float pitch;

        private ReturnPos(String dimension, double x, double y, double z, float yaw, float pitch) {
            this.dimension = dimension;
            this.x = x;
            this.y = y;
            this.z = z;
            this.yaw = yaw;
            this.pitch = pitch;
        }
    }
}
