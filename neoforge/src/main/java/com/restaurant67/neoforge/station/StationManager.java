package com.restaurant67.neoforge.station;

import com.restaurant67.common.R67Constants;
import com.restaurant67.neoforge.R67Chat;
import com.restaurant67.neoforge.R67Advancements;
import com.restaurant67.neoforge.R67Sounds;
import com.restaurant67.neoforge.SealedRegions;
import com.restaurant67.neoforge.SureHitNeutralizer;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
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
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.portal.DimensionTransition;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * 饥饿站台数据与运行期控制（EXPANSION §D + 本轮大改造）。
 *
 * <p>采用独立站台 pocket 维度 {@code restaurant67:station}（虚空世界）：
 * deploy 时在站台维度分配区域并程序化生成垂直圆柱塔楼（{@link StationTower}），
 * 捕获展开处附近的实体随机分配楼层并传送进去；美食升降板（{@link FoodPlatformEntity}）
 * 承载 3×3 食物格沿中央竖井逐层下降，上层先吃、下层吃剩。
 *
 * <p>本轮改造要点：
 * <ol>
 *   <li>楼层权限：不同楼层的实体不能在本层之外放置/破坏方块（{@link #mayModifyBlock}）。</li>
 *   <li>升降板可站立：平台实体带碰撞箱，顶面与楼面齐平。</li>
 *   <li>严格限制换层 + 回退：跑到别人楼层者被送回自己楼层；例外走 {@link StationFloorPass} 钩子。</li>
 *   <li>饥饿机制杀：长时间吃不到食物会被处决（必中，先查 {@link SureHitNeutralizer}）。</li>
 *   <li>取食规则：非玩家实体自动取走本层一份；玩家右键手动取。</li>
 *   <li>九格刷新：3×3 食物格循环刷新。</li>
 *   <li>空木碗：某格食物被拿走 → 该格变为木碗。</li>
 *   <li>黄金巨蟒：全部食物被取走只剩木碗 → 全部木碗变蟒（{@link StationGoldenPythonEntity}）。</li>
 *   <li>吃蟒：一堆严重负面状态。</li>
 *   <li>吃完即消失：蟒被吃后该格清空。</li>
 *   <li>持续时间 ×3 且可配置：见 {@link StationConfig}。</li>
 * </ol>
 *
 * <p>数据统一存于主世界 SavedData（owner-keyed），跨维度共享同一份状态。
 * 暴露 {@link #teleportToFloor(ServerPlayer, int)} 与 {@link #stealFoodFromAbove(ServerPlayer)}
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

    /** 复用既有 wang_pei 伤害类型（已在 bypass 标签中），避免新增共享伤害类型文件。 */
    private static final ResourceKey<DamageType> WANG_PEI = ResourceKey.create(
            Registries.DAMAGE_TYPE, ResourceLocation.fromNamespaceAndPath(R67Constants.MOD_ID, "wang_pei"));

    /** 捕获半径（格）。 */
    public static final int CAPTURE_RADIUS = 16;
    /** 原基线持续时间（tick）；实际使用 {@link StationConfig#durationTicks()}（默认 ×3）。 */
    public static final long BASE_DURATION_TICKS = StationConfig.BASE_DURATION_TICKS;
    /** 基线冷却（tick）；实际使用 {@link StationConfig#cooldownTicks()}。 */
    public static final int COOLDOWN_TICKS = StationConfig.DEFAULT_COOLDOWN_TICKS;
    /** 一次「上层食物传送」最多搬运份数。 */
    public static final int STEAL_BATCH = 3;
    /** 非玩家实体自动取食的回血量。 */
    private static final float FEED_HEAL = 4.0F;
    /** 客户端状态同步间隔（tick）。 */
    private static final long SYNC_INTERVAL = 40L;

    /** 平台可选食物（原版简单食物，无 NBT，便于按 id 持久化）。 */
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
    /**
     * 玩家当前是否身处站台维度。
     *
     * <p>站台内禁止展开任何领域（防止把必中叠进站台里）。
     */
    public static boolean isPlayerInStation(ServerPlayer player) {
        return player != null && player.level() instanceof ServerLevel level
                && level.dimension().equals(STATION_DIM);
    }

    public static boolean hasActiveGlobal(MinecraftServer server, UUID owner) {
        return get(server).hasActive(owner);
    }

    // ------------------------------------------------------------------
    // 展开 / 捕获
    // ------------------------------------------------------------------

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
        long duration = StationConfig.durationTicks();
        int region = nextRegionIndex++;
        int baseX = region * StationTower.REGION_SPACING;
        int baseZ = 0;

        StationState state = new StationState(owner.getUUID(),
                origin.dimension().location().toString(),
                owner.getX(), owner.getY(), owner.getZ(), owner.getYRot(), owner.getXRot(),
                region, baseX, baseZ, now, now + duration);
        state.nextDescentTick = now + StationConfig.descentIntervalTicks();
        state.platformFloor = StationTower.FLOORS - 1;
        state.grid.refill(station.random, FOOD_POOL);

        // 先生成塔楼与平台
        StationTower.buildTower(station, baseX, baseZ);
        spawnPlatform(station, state);

        // 捕获展开处附近实体：必中捕获前先查 SureHitNeutralizer
        double captureRadius = StationConfig.captureRadius();
        AABB area = new AABB(state.ox - captureRadius, state.oy - captureRadius, state.oz - captureRadius,
                state.ox + captureRadius, state.oy + captureRadius, state.oz + captureRadius);
        for (LivingEntity entity : origin.getEntitiesOfClass(LivingEntity.class, area)) {
            if (entity.isDeadOrDying() || entity.isSpectator()) {
                continue;
            }
            double dx = entity.getX() - state.ox;
            double dy = entity.getY() - state.oy;
            double dz = entity.getZ() - state.oz;
            if (dx * dx + dy * dy + dz * dz > captureRadius * captureRadius) {
                continue;
            }
            // 必中反制：简易领域/落花之情可中和本次捕获
            if (SureHitNeutralizer.isNeutralized(origin, entity)) {
                continue;
            }
            captureEntity(station, state, entity, now);
        }

        // 展开即给每一层铺满原版生物，避免出现空层（数量由 npcPerFloor 配置）
        for (int floor = 0; floor < StationTower.FLOORS; floor++) {
            ensureFloorNpcs(station, state, floor, now);
        }

        // 顶层先送达一次：分配在顶层的生物立刻自动取食（需求 5）
        onFloorArrive(station, state, now);

        // 入场券模式：站台不再算「领域展开」，因此不注册封闭球、也不在主世界留结界标记。
        // 站台内的约束由楼层规则（StationEvents / enforceFloors）负责。

        active.put(state.owner, state);
        setDirty();
        origin.playSound(null, state.ox, state.oy, state.oz,
                R67Sounds.DOMAIN_OPEN.get(), SoundSource.PLAYERS, 0.9F, 0.8F);
        R67Chat.sayAsPlayer(origin, owner, "欢迎来到饥饿站台，食物从天而降，上层先吃，下层吃剩；"
                + "记住，站台上吃不到饭是会被配的。");
        syncAll(server);
        return true;
    }

    /** 捕获单个实体：记录原位、随机分配楼层并传送进站台。 */
    private void captureEntity(ServerLevel station, StationState state, LivingEntity entity, long now) {
        int floor = station.random.nextInt(StationTower.FLOORS);
        Captured record = new Captured(entity.getUUID(),
                entity.level().dimension().location().toString(),
                entity.getX(), entity.getY(), entity.getZ(), entity.getYRot(), entity.getXRot(),
                floor, entity instanceof ServerPlayer);
        // 饥饿计时起点：捕获即算吃过一次，给玩家一轮缓冲
        record.lastFedTick = now;
        double[] pos = standingPos(state, floor, entity.getUUID());
        boolean moved;
        if (entity instanceof ServerPlayer player) {
            R67Advancements.award(player, "station_arrive");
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

    // ------------------------------------------------------------------
    // 平台 / 九格维护
    // ------------------------------------------------------------------

    /** 生成/重建食物平台实体并同步显示数据。 */
    private void spawnPlatform(ServerLevel station, StationState state) {
        FoodPlatformEntity platform = StationRegistries.FOOD_PLATFORM.get().create(station);
        if (platform == null) {
            return;
        }
        platform.setStationOwner(state.owner);
        platform.setPos(state.baseX + 0.5D, StationTower.platformY(state.platformFloor), state.baseZ + 0.5D);
        syncPlatformData(platform, state);
        if (station.addFreshEntity(platform)) {
            state.platformId = platform.getUUID();
        }
    }

    /** 取当前平台实体；区块未加载或实体缺失时返回 null。 */
    private FoodPlatformEntity platformEntity(ServerLevel station, StationState state) {
        if (state.platformId == null) {
            return null;
        }
        Entity entity = station.getEntity(state.platformId);
        return entity instanceof FoodPlatformEntity platform && !platform.isRemoved() ? platform : null;
    }

    /** 把平台挪到其当前楼层（顶面与楼面齐平）。 */
    private void movePlatform(FoodPlatformEntity platform, StationState state) {
        platform.setPos(state.baseX + 0.5D, StationTower.platformY(state.platformFloor), state.baseZ + 0.5D);
        platform.setDeltaMovement(Vec3.ZERO);
    }

    /** 塔楼所在方块坐标（用于判断区块是否加载）。 */
    private static BlockPos towerPos(StationState state) {
        return new BlockPos(state.baseX, StationTower.BASE_Y, state.baseZ);
    }

    /** 把九格状态/楼层/食物数量同步到平台实体（客户端渲染用）。 */
    private void syncPlatformData(FoodPlatformEntity platform, StationState state) {
        int first = state.grid.firstFood();
        platform.setFoodCount(state.grid.foodCount());
        platform.setPlatformFloor(state.platformFloor);
        platform.setDisplayFood(first >= 0 ? state.grid.food(first) : ItemStack.EMPTY);
        platform.setCells(state.grid.displayStacks());
    }

    /** 九格全部刷新为食物，并清掉上一轮的蟒。 */
    private void refillGrid(ServerLevel station, StationState state) {
        state.grid.refill(station.random, FOOD_POOL);
        discardPythons(station, state);
        state.warnedEmpty = false;
    }

    /** 某格食物格的 X 坐标。 */
    private static double cellX(StationState state, int cell) {
        return state.baseX + 0.5D + StationTower.cellOffsetX(cell);
    }

    /** 某格食物格的 Z 坐标。 */
    private static double cellZ(StationState state, int cell) {
        return state.baseZ + 0.5D + StationTower.cellOffsetZ(cell);
    }

    /**
     * 按九格状态补齐/回收最终形态实体（黄金巨蟒 / 草莓塔），读档与区块重载后自愈。
     *
     * <p>两者互斥且共用 pythonIds 记录（同一格只会是其中一种）。
     */
    private void ensurePythons(ServerLevel station, StationState state) {
        double y = StationTower.platformY(state.platformFloor) + StationTower.PLATFORM_HEIGHT;
        for (int cell = 0; cell < StationFoodGrid.CELLS; cell++) {
            StationFoodGrid.Kind kind = state.grid.kind(cell);
            boolean wantPython = kind == StationFoodGrid.Kind.PYTHON;
            boolean wantTower = kind == StationFoodGrid.Kind.STRAWBERRY;
            boolean wantPlate = kind == StationFoodGrid.Kind.BOWL;
            boolean wanted = wantPython || wantTower || wantPlate;
            UUID id = state.pythonIds.get(cell);
            Entity existing = id == null ? null : station.getEntity(id);
            boolean alive = existing != null && !existing.isRemoved()
                    && (wantPython ? existing instanceof StationGoldenPythonEntity
                            : wantTower ? existing instanceof StationStrawberryTowerEntity
                            : wantPlate && existing instanceof StationPlateEntity);
            if (wanted && !alive) {
                if (existing != null) {
                    existing.discard();
                    state.pythonIds.remove(cell);
                }
                if (!station.hasChunkAt(new BlockPos((int) cellX(state, cell), (int) y, (int) cellZ(state, cell)))) {
                    continue;
                }
                Entity spawned;
                if (wantPython) {
                    StationGoldenPythonEntity python =
                            StationRegistries.STATION_GOLDEN_PYTHON.get().create(station);
                    if (python == null) {
                        continue;
                    }
                    python.setStationOwner(state.owner);
                    python.setCellIndex(cell);
                    spawned = python;
                } else if (wantTower) {
                    StationStrawberryTowerEntity tower =
                            StationRegistries.STATION_STRAWBERRY_TOWER.get().create(station);
                    if (tower == null) {
                        continue;
                    }
                    tower.setStationOwner(state.owner);
                    tower.setCellIndex(cell);
                    spawned = tower;
                } else {
                    // 空盘：食物被取走后摆在该格上（几何来自 plate.bbmodel）
                    StationPlateEntity plate =
                            StationRegistries.STATION_PLATE.get().create(station);
                    if (plate == null) {
                        continue;
                    }
                    plate.setStationOwner(state.owner);
                    plate.setCellIndex(cell);
                    spawned = plate;
                }
                spawned.moveTo(cellX(state, cell), y, cellZ(state, cell), 0.0F, 0.0F);
                if (station.addFreshEntity(spawned)) {
                    state.pythonIds.put(cell, spawned.getUUID());
                }
            } else if (!wanted && alive) {
                existing.discard();
                state.pythonIds.remove(cell);
            } else if (wanted && alive) {
                if (Math.abs(existing.getY() - y) > 0.05D) {
                    existing.moveTo(cellX(state, cell), y, cellZ(state, cell), existing.getYRot(), existing.getXRot());
                    existing.setDeltaMovement(Vec3.ZERO);
                }
            }
        }
    }

    /** 清掉全部蟒实体（刷新/溃散时）。 */
    private void discardPythons(ServerLevel station, StationState state) {
        for (UUID id : new ArrayList<>(state.pythonIds.values())) {
            Entity entity = station.getEntity(id);
            if (entity != null) {
                entity.discard();
            }
        }
        state.pythonIds.clear();
    }

    // ------------------------------------------------------------------
    // 每层生物 / 楼层刷新 / 手动召唤
    // ------------------------------------------------------------------

    /** 每层可自动补充的原版生物池。 */
    private static final EntityType<?>[] NPC_TYPES = {
            EntityType.ZOMBIE, EntityType.SKELETON, EntityType.SPIDER, EntityType.CREEPER,
            EntityType.PIG, EntityType.COW, EntityType.SHEEP, EntityType.CHICKEN
    };

    /** 统计某层还活着的普通实体（非玩家）。 */
    private int countLivingNpcs(ServerLevel station, StationState state, int floor) {
        int alive = 0;
        for (Captured record : state.captured.values()) {
            if (record.isPlayer || record.floor != floor) {
                continue;
            }
            Entity entity = station.getEntity(record.id);
            if (entity instanceof LivingEntity living && living.isAlive()) {
                alive++;
            }
        }
        return alive;
    }

    /** 某层生物不足时补到配置数量，保证不会出现空层。 */
    private void ensureFloorNpcs(ServerLevel station, StationState state, int floor, long now) {
        int want = StationConfig.npcPerFloor();
        if (want <= 0 || floor < 0) {
            return;
        }
        int have = countLivingNpcs(station, state, floor);
        for (int i = have; i < want; i++) {
            spawnNpc(station, state, floor, now);
        }
    }

    /** 在指定层环状走道上生成一只随机原版生物，并登记为被捕获者（参与取食与饥饿）。 */
    private void spawnNpc(ServerLevel station, StationState state, int floor, long now) {
        EntityType<?> type = NPC_TYPES[station.random.nextInt(NPC_TYPES.length)];
        Entity entity = type.create(station);
        if (entity == null) {
            return;
        }
        double angle = station.random.nextDouble() * Math.PI * 2.0D;
        double mid = (StationTower.HOLE_RADIUS + StationTower.OUTER_RADIUS) / 2.0D;
        double x = state.baseX + 0.5D + mid * Math.cos(angle);
        double z = state.baseZ + 0.5D + mid * Math.sin(angle);
        double y = StationTower.standY(floor);
        entity.moveTo(x, y, z, station.random.nextFloat() * 360.0F, 0.0F);
        if (!station.addFreshEntity(entity)) {
            return;
        }
        Captured record = new Captured(entity.getUUID(),
                station.dimension().location().toString(),
                x, y, z, entity.getYRot(), entity.getXRot(), floor, false);
        record.lastFedTick = now;
        state.captured.put(record.id, record);
        setDirty();
    }

    /** 每 N 次升降：把所有被捕获者重新随机分配楼层并传送到新位置。 */
    private void shuffleFloors(ServerLevel station, StationState state) {
        List<UUID> ids = new ArrayList<>(state.captured.keySet());
        if (ids.isEmpty()) {
            return;
        }
        Collections.shuffle(ids, new java.util.Random(station.random.nextLong()));
        for (int i = 0; i < ids.size(); i++) {
            Captured record = state.captured.get(ids.get(i));
            if (record == null) {
                continue;
            }
            int floor = i % StationTower.FLOORS;
            record.floor = floor;
            Entity entity = station.getEntity(record.id);
            if (entity == null || !entity.isAlive()) {
                continue;
            }
            double[] pos = standingPos(state, floor, record.id);
            if (entity instanceof ServerPlayer player) {
                player.teleportTo(station, pos[0], pos[1], pos[2], player.getYRot(), player.getXRot());
                player.displayClientMessage(Component.translatable(
                        "message.restaurant67.station.reshuffled", floor + 1), true);
            } else {
                entity.setPos(pos[0], pos[1], pos[2]);
                entity.setDeltaMovement(Vec3.ZERO);
            }
        }
        broadcastStation(station, state,
                Component.translatable("message.restaurant67.station.floors_shuffled"));
        setDirty();
    }

    /** 移除指定数量的蟒/塔（优先蟒），返回实际移除数。 */
    private int consumeUpgrades(ServerLevel station, StationState state, int count) {
        int removed = 0;
        for (int i = 0; i < count; i++) {
            int cell = state.grid.firstPython();
            if (cell < 0) {
                cell = state.grid.firstStrawberry();
            }
            if (cell < 0) {
                break;
            }
            state.grid.clearCell(cell);
            UUID id = state.pythonIds.remove(cell);
            if (id != null) {
                Entity entity = station.getEntity(id);
                if (entity != null) {
                    entity.discard();
                }
            }
            removed++;
        }
        if (removed > 0) {
            FoodPlatformEntity platform = platformEntity(station, state);
            if (platform != null) {
                syncPlatformData(platform, state);
            }
            setDirty();
        }
        return removed;
    }

    /**
     * 蹲下右键平台：食物已被吃空（全是盘子）时，随机召唤 N 个黄金巨蟒 / 草莓塔。
     *
     * <p>替代「自动变出蟒」的新入口：数量与蟒/塔比例都随机，配合普通实体每层吃掉 1~2 个，
     * 保证站台上一定有人饿肚子。
     */
    public boolean summonUpgrades(ServerPlayer player, UUID stationOwner) {
        StationState state = findStateFor(stationOwner);
        if (state == null || !(player.level() instanceof ServerLevel station)) {
            return false;
        }
        Captured record = state.captured.get(player.getUUID());
        boolean isOwner = state.owner.equals(player.getUUID());
        if (record == null && !isOwner) {
            return false;
        }
        if (record != null && record.floor != state.platformFloor) {
            player.displayClientMessage(Component.translatable(
                    "message.restaurant67.station.not_my_floor", state.platformFloor + 1), true);
            return false;
        }
        if (!state.grid.allFoodGone()) {
            player.displayClientMessage(Component.translatable(
                    "message.restaurant67.station.summon_has_food"), true);
            return false;
        }
        if (state.grid.upgradeCount() > 0) {
            player.displayClientMessage(Component.translatable(
                    "message.restaurant67.station.summon_already"), true);
            return false;
        }
        int min = StationConfig.upgradeCountMin();
        int max = StationConfig.upgradeCountMax();
        int count = min + station.random.nextInt(Math.max(1, max - min + 1));
        count = Math.min(count, StationFoodGrid.CELLS);
        List<Integer> cells = new ArrayList<>();
        for (int i = 0; i < StationFoodGrid.CELLS; i++) {
            cells.add(i);
        }
        Collections.shuffle(cells, new java.util.Random(station.random.nextLong()));
        float towerChance = StationConfig.strawberryChance();
        for (int i = 0; i < count; i++) {
            int cell = cells.get(i);
            boolean tower = station.random.nextFloat() < towerChance;
            state.grid.setKind(cell, tower ? StationFoodGrid.Kind.STRAWBERRY : StationFoodGrid.Kind.PYTHON);
        }
        state.warnedEmpty = false;
        afterGridChanged(station, state);
        R67Advancements.award(player, "station_summon");
        broadcastStation(station, state, Component.translatable(
                "message.restaurant67.station.summoned", count));
        return true;
    }

    /**
     * 检查「全部食物被取走」。
     *
     * <p>不再自动变出黄金巨蟒/草莓塔——改由玩家蹲下 + 右键平台手动召唤（见 summonUpgrades），
     * 这里只负责在第一次吃空时提示一次。
     */
    private void checkAllFoodGone(ServerLevel station, StationState state) {
        if (!state.grid.allFoodGone()) {
            state.warnedEmpty = false;
            return;
        }
        if (state.grid.upgradeCount() > 0 || state.warnedEmpty) {
            return;
        }
        state.warnedEmpty = true;
        broadcastStation(station, state,
                Component.translatable("message.restaurant67.station.summon_hint"));
    }

    /** 每格变化后统一收尾：转蟒判定 + 平台同步 + 脏标记。 */
    private void afterGridChanged(ServerLevel station, StationState state) {
        checkAllFoodGone(station, state);
        FoodPlatformEntity platform = platformEntity(station, state);
        if (platform != null) {
            syncPlatformData(platform, state);
        }
        ensurePythons(station, state);
        setDirty();
    }

    // ------------------------------------------------------------------
    // tick 驱动
    // ------------------------------------------------------------------

    /** 服务端每 tick 驱动：到期溃散、平台下降、取食/饥饿/越层校验、定时同步。 */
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
            // 平台丢失（区块重载、读档）时重建；区块未加载则等下个 tick
            FoodPlatformEntity platform = platformEntity(station, state);
            if (platform == null && station.hasChunkAt(towerPos(state))) {
                spawnPlatform(station, state);
                platform = platformEntity(station, state);
                changed = true;
            }
            // 逐层下降；到底重置九格并刷新食物
            if (now >= state.nextDescentTick) {
                state.platformFloor--;
                if (state.platformFloor < 0) {
                    state.platformFloor = StationTower.FLOORS - 1;
                    refillGrid(station, state);
                } else if (StationConfig.refillOnEachFloor()) {
                    // 可选：每层都刷新九格（需求 6 的另一种读法）
                    refillGrid(station, state);
                }
                state.nextDescentTick = now + StationConfig.descentIntervalTicks();
                if (platform != null) {
                    movePlatform(platform, state);
                    syncPlatformData(platform, state);
                }
                // 每升降 N 次：给所有人重新随机分配楼层
                state.descents++;
                int refreshEvery = StationConfig.floorRefreshEvery();
                if (refreshEvery > 0 && state.descents >= refreshEvery) {
                    state.descents = 0;
                    shuffleFloors(station, state);
                }
                onFloorArrive(station, state, now);
                changed = true;
            } else if (platform != null) {
                // 位置兜底：顶面必须与楼面齐平
                if (Math.abs(platform.getY() - StationTower.platformY(state.platformFloor)) > 0.05D) {
                    movePlatform(platform, state);
                }
            }
            // 黄金巨蟒实体自愈（读档/区块重载）
            ensurePythons(station, state);
            // 饥饿处决（需求 4）
            if (now % 20L == 0L) {
                checkStarvation(station, state, now);
            }
            // 越层回退（需求 3）
            if (now % 5L == 0L) {
                enforceFloors(station, state);
            }
            // 捕获校验：死亡/移除/离开站台维度的记录清理
            if (cleanupCaptured(station, state)) {
                changed = true;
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

    /** 平台到达某层：非玩家实体自动取走一份食物（需求 5）。 */
    private void onFloorArrive(ServerLevel station, StationState state, long now) {
        // 每层补原版生物：保证不会出现空层
        ensureFloorNpcs(station, state, state.platformFloor, now);
        boolean took = false;
        if (StationConfig.autoFeedMobs()) {
            for (Captured record : state.captured.values()) {
                if (record.isPlayer || record.floor != state.platformFloor) {
                    continue;
                }
                Entity entity = station.getEntity(record.id);
                if (!(entity instanceof LivingEntity living) || living.isDeadOrDying()) {
                    continue;
                }
                int cell = state.grid.firstFood();
                if (cell < 0) {
                    break;
                }
                state.grid.takeFood(cell);
                living.heal(FEED_HEAL);
                record.lastFedTick = now;
                record.warned = false;
                took = true;
            }
        }
        // 该层有普通实体时，它们会吃掉 1~2 个蟒/塔，保证食物一定在减少
        if (countLivingNpcs(station, state, state.platformFloor) > 0) {
            int eatMin = StationConfig.npcEatMin();
            int eatMax = StationConfig.npcEatMax();
            if (eatMax > 0) {
                int want = eatMin + station.random.nextInt(eatMax - eatMin + 1);
                if (consumeUpgrades(station, state, want) > 0) {
                    took = true;
                }
            }
        }
        if (took) {
            FoodPlatformEntity platform = platformEntity(station, state);
            if (platform != null) {
                syncPlatformData(platform, state);
            }
            setDirty();
        }
        checkAllFoodGone(station, state);
    }

    /** 饥饿机制杀：长时间吃不到食物处决（必中，先查中和）。 */
    private void checkStarvation(ServerLevel station, StationState state, long now) {
        if (!StationConfig.enforceStarvation()) {
            return;
        }
        long timeout = StationConfig.starveTimeoutTicks();
        for (Captured record : new ArrayList<>(state.captured.values())) {
            Entity entity = station.getEntity(record.id);
            if (!(entity instanceof LivingEntity living) || living.isDeadOrDying()) {
                continue;
            }
            if (record.lastFedTick <= 0L) {
                record.lastFedTick = now;
                continue;
            }
            long hungry = now - record.lastFedTick;
            if (hungry >= timeout / 2L && hungry < timeout && !record.warned) {
                record.warned = true;
                if (living instanceof ServerPlayer player) {
                    player.displayClientMessage(
                            Component.translatable("message.restaurant67.station.starve_warn"), true);
                }
            }
            if (hungry < timeout) {
                continue;
            }
            // 草莓庇护：吃掉草莓塔后的免疫窗口，直接跳过本轮判定并重新计时
            if (living.hasEffect(StationEffects.STRAWBERRY_GRACE)) {
                record.lastFedTick = now;
                record.warned = false;
                continue;
            }
            // 必中反制：被中和则本轮跳过，重新计时
            if (SureHitNeutralizer.isNeutralized(station, living)) {
                record.lastFedTick = now;
                record.warned = false;
                if (living instanceof ServerPlayer player) {
                    player.displayClientMessage(
                            Component.translatable("message.restaurant67.station.starve_neutralized"), true);
                }
                continue;
            }
            record.lastFedTick = now;
            record.warned = false;
            if (living instanceof ServerPlayer player) {
                player.displayClientMessage(
                        Component.translatable("message.restaurant67.station.starved"), false);
                broadcastStation(station, state, Component.translatable(
                        "message.restaurant67.station.starved_bc", player.getGameProfile().getName()));
            }
            forceKill(station, living);
        }
    }

    /** 草莓庇护免疫时长（tick）：600 = 30 秒。 */
    private static final int STRAWBERRY_GRACE_TICKS = 600;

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

    /** 越层回退：跑到别人楼层的实体被送回自己楼层（例外走 {@link StationFloorPass}）。 */
    private void enforceFloors(ServerLevel station, StationState state) {
        if (!StationConfig.enforceFloorReturn()) {
            return;
        }
        for (Captured record : state.captured.values()) {
            Entity entity = station.getEntity(record.id);
            if (entity == null || entity.isRemoved()) {
                continue;
            }
            if (entity instanceof LivingEntity living && living.isDeadOrDying()) {
                continue;
            }
            int current = StationTower.floorAt(entity.getY());
            if (current == record.floor) {
                continue;
            }
            // 例外：奇异法术拥有者可自由换层（TODO 钩子，本模块不 import 其它模块）
            if (StationFloorPass.allows(entity)) {
                continue;
            }
            double[] pos = standingPos(state, record.floor, record.id);
            if (entity instanceof ServerPlayer player) {
                player.teleportTo(station, pos[0], pos[1], pos[2], player.getYRot(), player.getXRot());
                player.displayClientMessage(Component.translatable(
                        "message.restaurant67.station.floor_return", record.floor + 1), true);
            } else {
                entity.setPos(pos[0], pos[1], pos[2]);
                entity.setDeltaMovement(Vec3.ZERO);
            }
        }
    }

    /** 清理已死亡/已离开站台的捕获记录；返回是否有变化。 */
    private boolean cleanupCaptured(ServerLevel station, StationState state) {
        boolean changed = false;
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
        return changed;
    }

    // ------------------------------------------------------------------
    // 溃散 / 回归
    // ------------------------------------------------------------------

    /**
     * 领域溃散：捕获者传回原位、清理塔楼/平台/蟒/标记结界、移除封闭球。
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
        // 丢弃平台与黄金巨蟒
        if (station != null) {
            if (state.platformId != null) {
                Entity platform = station.getEntity(state.platformId);
                if (platform != null) {
                    platform.discard();
                }
            }
            discardPythons(station, state);
            StationTower.clearTower(station, state.baseX, state.baseZ);
        }
        origin.playSound(null, state.ox, state.oy, state.oz,
                R67Sounds.DOMAIN_CLOSE.get(), SoundSource.PLAYERS, 0.8F, 0.9F);
        ServerPlayer owner = server.getPlayerList().getPlayer(state.owner);
        if (owner != null) {
            owner.displayClientMessage(Component.translatable(reasonKey), true);
            owner.getCooldowns().addCooldown(StationRegistries.STATION_TALISMAN.get(),
                    StationConfig.cooldownTicks());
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

    // ------------------------------------------------------------------
    // 取食 / 吃蟒 / 联动 API
    // ------------------------------------------------------------------

    /**
     * 玩家右键平台取食（需求 5：玩家手动取；需求 9：只有蟒时就吃蟒）。
     *
     * @return true 表示成功取食/吃蟒
     */
    public boolean takeFood(ServerPlayer player, UUID stationOwner) {
        StationState state = active.get(stationOwner);
        if (state == null || !(player.level() instanceof ServerLevel station)) {
            return false;
        }
        boolean isOwner = state.owner.equals(player.getUUID());
        Captured record = state.captured.get(player.getUUID());
        if (record == null && !isOwner) {
            return false;
        }
        long now = station.getGameTime();
        // 严格楼层：平台不在本层时够不着
        if (record != null && record.floor != state.platformFloor) {
            player.displayClientMessage(Component.translatable(
                    "message.restaurant67.station.not_my_floor", state.platformFloor + 1), true);
            return false;
        }
        int cell = state.grid.firstFood();
        if (cell >= 0) {
            ItemStack taken = state.grid.takeFood(cell);
            // 必须先取显示名：Inventory.add(...) 会把传入的 stack 数量清零（成功后变成空堆）
            Component foodName = taken.getHoverName();
            giveFood(player, taken);
            if (record != null) {
                record.lastFedTick = now;
                record.warned = false;
            }
            player.displayClientMessage(Component.translatable(
                    "message.restaurant67.station.taken", foodName), true);
            afterGridChanged(station, state);
            setDirty();
            return true;
        }
        int pythonCell = state.grid.firstPython();
        if (pythonCell >= 0) {
            return eatGoldenPythonAt(player, state, pythonCell);
        }
        int towerCell = state.grid.firstStrawberry();
        if (towerCell >= 0) {
            return eatStrawberryTowerAt(station, state, player, towerCell);
        }
        player.displayClientMessage(Component.translatable("message.restaurant67.station.empty"), true);
        return false;
    }

    /** 右键黄金巨蟒实体：吃掉（需求 9/10）。 */
    public boolean eatGoldenPython(ServerPlayer player, StationGoldenPythonEntity python) {
        if (!(player.level() instanceof ServerLevel station)) {
            return false;
        }
        StationState state = python.getStationOwner() == null ? null : active.get(python.getStationOwner());
        if (state == null) {
            state = findStateFor(player.getUUID());
        }
        if (state == null) {
            return false;
        }
        int cell = python.getCellIndex();
        if (state.grid.kind(cell) != StationFoodGrid.Kind.PYTHON) {
            return false;
        }
        return eatGoldenPythonAt(player, state, cell);
    }

    /** 吃掉第 cell 格的黄金巨蟒：重负面状态 + 该格清空。 */
    private boolean eatGoldenPythonAt(ServerPlayer player, StationState state, int cell) {
        if (!(player.level() instanceof ServerLevel station)) {
            return false;
        }
        Captured record = state.captured.get(player.getUUID());
        if (record != null && record.floor != state.platformFloor) {
            player.displayClientMessage(Component.translatable(
                    "message.restaurant67.station.not_my_floor", state.platformFloor + 1), true);
            return false;
        }
        // 必中反制：被中和时蟒保留
        if (SureHitNeutralizer.isNeutralized(station, player)) {
            player.displayClientMessage(Component.translatable(
                    "message.restaurant67.station.python_neutralized"), true);
            return false;
        }
        // 严重负面状态
        player.addEffect(new MobEffectInstance(MobEffects.CONFUSION, 1200, 2));
        player.addEffect(new MobEffectInstance(MobEffects.POISON, 600, 2));
        player.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 1200, 2));
        player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 1200, 2));
        player.addEffect(new MobEffectInstance(MobEffects.HUNGER, 1200, 3));
        player.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 300, 0));
        player.addEffect(new MobEffectInstance(MobEffects.DIG_SLOWDOWN, 1200, 1));
        // 该格变空（需求 10）
        state.grid.clearCell(cell);
        UUID pythonId = state.pythonIds.remove(cell);
        if (pythonId != null) {
            Entity python = station.getEntity(pythonId);
            if (python != null) {
                python.discard();
            }
        }
        long now = station.getGameTime();
        if (record != null) {
            record.lastFedTick = now;
            record.warned = false;
        }
        player.displayClientMessage(Component.translatable(
                "message.restaurant67.station.python_eaten").withStyle(ChatFormatting.DARK_GREEN), true);
        afterGridChanged(station, state);
        setDirty();
        return true;
    }

    /** 右键草莓塔实体：吃掉（由实体 interact 调用）。 */
    public boolean eatStrawberryTower(ServerPlayer player, StationStrawberryTowerEntity tower) {
        if (!(player.level() instanceof ServerLevel station)) {
            return false;
        }
        StationState state = findStateFor(tower.getStationOwner());
        if (state == null) {
            return false;
        }
        return eatStrawberryTowerAt(station, state, player, tower.getCellIndex());
    }

    /**
     * 吃掉该格草莓塔：获得「草莓庇护」——在 STRAWBERRY_GRACE_TICKS 内免疫站台饿死判定。
     *
     * <p>草莓塔是绝望时刻的续命道具，因此不做必中反制检查（自愿食用）。
     */
    private boolean eatStrawberryTowerAt(ServerLevel station, StationState state,
                                         ServerPlayer player, int cell) {
        Captured record = state.captured.get(player.getUUID());
        if (record != null && record.floor != state.platformFloor) {
            player.displayClientMessage(Component.translatable(
                    "message.restaurant67.station.not_my_floor", state.platformFloor + 1), true);
            return false;
        }
        if (!state.grid.isStrawberry(cell)) {
            return false;
        }
        state.grid.clearCell(cell);
        UUID towerId = state.pythonIds.remove(cell);
        if (towerId != null) {
            Entity tower = station.getEntity(towerId);
            if (tower != null) {
                tower.discard();
            }
        }
        long now = station.getGameTime();
        if (record != null) {
            record.lastFedTick = now;
            record.warned = false;
        }
        player.addEffect(new MobEffectInstance(StationEffects.STRAWBERRY_GRACE,
                STRAWBERRY_GRACE_TICKS, 0, false, true, true));
        player.displayClientMessage(Component.translatable(
                "message.restaurant67.station.strawberry_eaten",
                STRAWBERRY_GRACE_TICKS / 20), true);
        afterGridChanged(station, state);
        setDirty();
        return true;
    }

    /**
     * sorcery 联动 API：把站台内的玩家传送到指定楼层（奇异法术拥有者的自由换层通道）。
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
     * sorcery 联动 API：把上层平台的食物传送过来（最多 {@link #STEAL_BATCH} 份）。
     *
     * <p>被搬走的格同样变成空木碗；九格见底时触发黄金巨蟒替换。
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
        if (state.platformFloor <= playerFloor || state.grid.allFoodGone()) {
            player.displayClientMessage(Component.translatable("message.restaurant67.station.steal_none"), true);
            return 0;
        }
        int taken = 0;
        int cell = state.grid.firstFood();
        while (taken < STEAL_BATCH && cell >= 0) {
            giveFood(player, state.grid.takeFood(cell));
            taken++;
            cell = state.grid.firstFood();
        }
        ServerLevel station = stationLevel(player.getServer());
        if (station != null) {
            long now = station.getGameTime();
            if (record != null) {
                record.lastFedTick = now;
                record.warned = false;
            }
            afterGridChanged(station, state);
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

    /** 按方块坐标找所在塔楼的站台。 */
    public StationState findStateByPos(ServerLevel level, BlockPos pos) {
        if (level.dimension() != STATION_DIM) {
            return null;
        }
        for (StationState state : active.values()) {
            if (StationTower.insideTower(state.baseX, state.baseZ, pos)) {
                return state;
            }
        }
        return null;
    }

    /**
     * 楼层权限判定（需求 1）：越层放置/破坏方块返回 false。
     *
     * <p>只在站台塔楼范围内生效；老板本人与管理员（权限 2）不受限。
     */
    public static boolean mayModifyBlock(ServerLevel level, Player player, BlockPos pos) {
        if (player == null || level == null || pos == null) {
            return true;
        }
        if (level.dimension() != STATION_DIM || !StationConfig.enforceFloorProtection()) {
            return true;
        }
        StationManager manager = get(level);
        StationState state = manager.findStateByPos(level, pos);
        if (state == null) {
            return true;
        }
        if (player instanceof ServerPlayer serverPlayer && serverPlayer.hasPermissions(2)) {
            return true;
        }
        if (state.owner.equals(player.getUUID())) {
            return true;
        }
        Captured record = state.captured.get(player.getUUID());
        if (record == null) {
            return false;
        }
        int blockFloor = StationTower.floorAtBlock(pos.getY());
        return blockFloor >= 0 && record.floor == blockFloor;
    }

    /** 给玩家食物：进背包，满则掉落脚下。 */
    private static void giveFood(ServerPlayer player, ItemStack stack) {
        if (stack.isEmpty()) {
            return;
        }
        if (!player.getInventory().add(stack)) {
            player.spawnAtLocation(stack);
        }
    }

    /** 向该站台内的所有玩家播报系统消息。 */
    private static void broadcastStation(ServerLevel station, StationState state, Component message) {
        for (ServerPlayer player : station.players()) {
            if (state.captured.containsKey(player.getUUID()) || state.owner.equals(player.getUUID())) {
                player.sendSystemMessage(message);
            }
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

    // ------------------------------------------------------------------
    // 持久化
    // ------------------------------------------------------------------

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
            CompoundTag gridTag = new CompoundTag();
            state.grid.save(gridTag);
            entry.put("Grid", gridTag);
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
                c.putLong("LastFed", record.lastFedTick);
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
            if (entry.contains("Grid", Tag.TAG_COMPOUND)) {
                state.grid.load(entry.getCompound("Grid"));
            }
            ListTag captured = entry.getList("Captured", Tag.TAG_COMPOUND);
            for (int j = 0; j < captured.size(); j++) {
                CompoundTag c = captured.getCompound(j);
                Captured record = new Captured(c.getUUID("Id"), c.getString("Dim"),
                        c.getDouble("X"), c.getDouble("Y"), c.getDouble("Z"),
                        c.getFloat("Yaw"), c.getFloat("Pitch"),
                        c.getInt("Floor"), c.getBoolean("Player"));
                record.lastFedTick = c.getLong("LastFed");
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
    /** 已经下降过的层数（用于「每 N 次升降刷新楼层」）。 */
    public int descents;
    /** 是否已经播报过「食物吃完，可以蹲下右键召唤」的提示。 */
    public boolean warnedEmpty;
        /** 3×3 九格食物状态。 */
        public final StationFoodGrid grid = new StationFoodGrid();
        public final Map<UUID, Captured> captured = new HashMap<>();
        /** 平台实体 UUID（运行期，读档后重建）。 */
        public UUID platformId;
        /** 黄金巨蟒：格位 -> 实体 UUID（运行期，读档后按九格状态重建）。 */
        public final Map<Integer, UUID> pythonIds = new HashMap<>();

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
        /** 最近一次吃到东西的 gameTime（饥饿计时）。 */
        public long lastFedTick;
        /** 是否已经发过「快饿死了」的提醒。 */
        public boolean warned;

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
