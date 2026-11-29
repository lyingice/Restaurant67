package com.restaurant67.neoforge.intestine;

import com.restaurant67.neoforge.SureHitNeutralizer;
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
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * 肠道维度管理器（SavedData，全局唯一，挂在主世界数据槽）。
 *
 * <p>职责：
 * <ul>
 *   <li>按宿主 UUID 分配/复用独立区域(region)并持久化绑定；</li>
 *   <li>enterBody：把入侵者按「主世界 1 格 = 肠道 4 格」传送到宿主对应坐标；</li>
 *   <li>exitBody / forceExpel：传回宿主身边并清理绑定；</li>
 *   <li>hostForBlock：按区域反查宿主（破坏伤害用，见 IntestineEvents）。</li>
 * </ul>
 *
 * <p>区域分配：默认取宿主坐标 ×4 后所在的 256×256 网格单元（此时传送坐标严格等于 ×4）；
 * 若该单元已被其他宿主占用，则螺旋搜索最近空闲单元，并把入口放到该单元内的同相对位置。
 *
 * <p>首次分配区域时在肠道内 carve 出「入口腔室 + 垂直竖井 + 水平连接走廊」，
 * 入侵者获得缓降效果沿竖井滑入主隧道（无摔落伤害）。
 *
 * <p>公共 API 供 lead 的 tyranny/sorcery 模块接线；本模块不 import 任何尚未存在的模块类。
 */
public final class IntestineManager extends SavedData {

    private static final String DATA_NAME = "restaurant67_intestine";

    /** 宿主 UUID -> 区域绑定（含入口坐标与进入时的宿主位置）。 */
    private final Map<UUID, RegionBinding> hosts = new HashMap<>();
    /** 区域键 -> 宿主 UUID（hostForBlock 反查）。 */
    private final Map<Long, UUID> regionOwners = new HashMap<>();
    /** 入侵者 UUID -> 宿主 UUID。 */
    private final Map<UUID, UUID> intruders = new HashMap<>();

    public IntestineManager() {
    }

    /** 取（或创建）全局肠道数据（1.21.1 使用 SavedData.Factory）。任意维度传入均可，内部统一挂在主世界数据槽。 */
    public static IntestineManager get(ServerLevel level) {
        return level.getServer().overworld().getDataStorage().computeIfAbsent(
                new SavedData.Factory<>(IntestineManager::new, IntestineManager::load, null), DATA_NAME);
    }

    // ------------------------------------------------------------------
    // 公共 API
    // ------------------------------------------------------------------

    /**
     * 进入宿主体内：分配/复用宿主区域，把入侵者传送到肠道对应坐标（宿主坐标 ×4）。
     *
     * @return false 表示维度未加载/已在肠道内/宿主即本人
     */
    public boolean enterBody(ServerPlayer intruder, LivingEntity host) {
        if (intruder == host || intruder.getUUID().equals(host.getUUID())) {
            return false;
        }
        MinecraftServer server = intruder.getServer();
        ServerLevel intestine = server.getLevel(IntestineDimension.INTESTINE);
        if (intestine == null) {
            return false; // dimension JSON 未加载（datapack 缺失）
        }
        UUID intruderId = intruder.getUUID();
        if (intruders.containsKey(intruderId)) {
            return false; // 已在某宿主体内
        }
        UUID hostId = host.getUUID();
        RegionBinding binding = hosts.get(hostId);
        if (binding == null) {
            binding = allocateRegion(server, intestine, host);
            hosts.put(hostId, binding);
            regionOwners.put(IntestineDimension.packRegion(binding.rx, binding.rz), hostId);
            carveEntry(intestine, binding);
        }
        intruders.put(intruderId, hostId);
        setDirty();
        intruder.teleportTo(intestine, binding.entryX, binding.entryY, binding.entryZ,
                intruder.getYRot(), intruder.getXRot());
        intruder.resetFallDistance();
        // 缓降 30 秒：沿竖井缓缓滑入肠腔，避免摔落伤害
        intruder.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, 600, 0, false, false));
        intruder.displayClientMessage(
                Component.translatable("message.restaurant67.intestine.enter", host.getName()), false);
        IntestineNetwork.sendState(intruder, true, hostId, host.getName().getString());
        return true;
    }

    /**
     * 退出肠道：把入侵者传回宿主当前位置（宿主已卸载/死亡则回到进入时记录的位置）。
     *
     * @return false 表示该玩家没有肠道绑定且不在肠道维度
     */
    public boolean exitBody(ServerPlayer intruder) {
        MinecraftServer server = intruder.getServer();
        UUID hostId = intruders.remove(intruder.getUUID());
        boolean inDimension = intruder.serverLevel().dimension().equals(IntestineDimension.INTESTINE);
        if (hostId == null && !inDimension) {
            return false;
        }
        setDirty();
        RegionBinding binding = hostId == null ? null : hosts.get(hostId);
        LivingEntity host = hostId == null ? null : resolveHost(server, hostId);
        ServerLevel target;
        double x;
        double y;
        double z;
        if (host != null && host.isAlive() && host.level() instanceof ServerLevel hostLevel) {
            target = hostLevel;
            x = host.getX();
            y = host.getY();
            z = host.getZ();
        } else if (binding != null) {
            ServerLevel stored = server.getLevel(ResourceKey.create(
                    Registries.DIMENSION, ResourceLocation.parse(binding.returnDim)));
            target = stored != null ? stored : server.overworld();
            x = binding.returnX;
            y = binding.returnY;
            z = binding.returnZ;
        } else {
            target = server.overworld();
            BlockPos spawn = target.getSharedSpawnPos();
            x = spawn.getX() + 0.5D;
            y = spawn.getY();
            z = spawn.getZ() + 0.5D;
        }
        intruder.teleportTo(target, x, y, z, intruder.getYRot(), intruder.getXRot());
        intruder.resetFallDistance();
        intruder.removeEffect(MobEffects.SLOW_FALLING);
        intruder.displayClientMessage(
                Component.translatable("message.restaurant67.intestine.exit"), false);
        IntestineNetwork.sendState(intruder, false, null, "");
        return true;
    }

    /** 是否身处肠道（有绑定，或实际站在肠道维度里）。 */
    public boolean isInIntestine(ServerPlayer player) {
        return intruders.containsKey(player.getUUID())
                || player.serverLevel().dimension().equals(IntestineDimension.INTESTINE);
    }

    /** 取入侵者当前宿主实体；无绑定或宿主已卸载返回 null。 */
    public LivingEntity getHost(ServerPlayer intruder) {
        UUID hostId = intruders.get(intruder.getUUID());
        return hostId == null ? null : resolveHost(intruder.getServer(), hostId);
    }

    /** 取入侵者当前宿主 UUID（供 sorcery 等只做 UUID 判定的场合）。 */
    public UUID getHostUuid(ServerPlayer intruder) {
        return intruders.get(intruder.getUUID());
    }

    /**
     * 强制逼出（sorcery「加速消化系统」调用）：等价 exitBody，
     * 并附带宿主反胃反馈（必中反馈，先查 SureHitNeutralizer）。
     */
    public boolean forceExpel(ServerPlayer intruder) {
        UUID hostId = intruders.get(intruder.getUUID());
        boolean expelled = exitBody(intruder);
        if (hostId != null) {
            LivingEntity host = resolveHost(intruder.getServer(), hostId);
            if (host != null && host.isAlive() && host.level() instanceof ServerLevel hostLevel
                    && !SureHitNeutralizer.isNeutralized(hostLevel, host)) {
                host.addEffect(new MobEffectInstance(MobEffects.CONFUSION, 200, 0));
                if (host instanceof ServerPlayer hostPlayer) {
                    hostPlayer.displayClientMessage(
                            Component.translatable("message.restaurant67.intestine.expel_host"), false);
                }
            }
        }
        if (expelled) {
            intruder.displayClientMessage(
                    Component.translatable("message.restaurant67.intestine.expelled"), false);
        }
        return expelled;
    }

    /** 逼出某宿主体内的所有入侵者（sorcery「加速消化系统」联动调用）。返回逼出数量。 */
    public int expelIntrudersOf(LivingEntity host) {
        if (host == null || host.getServer() == null) {
            return 0;
        }
        UUID hostId = host.getUUID();
        java.util.List<ServerPlayer> targets = new java.util.ArrayList<>();
        for (Map.Entry<UUID, UUID> entry : intruders.entrySet()) {
            if (entry.getValue().equals(hostId)) {
                ServerPlayer intruder = host.getServer().getPlayerList().getPlayer(entry.getKey());
                if (intruder != null) {
                    targets.add(intruder);
                }
            }
        }
        int count = 0;
        for (ServerPlayer intruder : targets) {
            if (forceExpel(intruder)) {
                count++;
            }
        }
        return count;
    }

    /** 按肠道坐标反查宿主 UUID（破坏伤害用）；该区域无宿主返回 null。 */
    public UUID hostForBlock(ServerLevel intestineLevel, BlockPos pos) {
        int rx = Math.floorDiv(pos.getX(), IntestineDimension.REGION_SIZE);
        int rz = Math.floorDiv(pos.getZ(), IntestineDimension.REGION_SIZE);
        return regionOwners.get(IntestineDimension.packRegion(rx, rz));
    }

    /** 按 UUID 在全服查找宿主实体（玩家或生物）。 */
    public static LivingEntity resolveHost(MinecraftServer server, UUID hostId) {
        ServerPlayer player = server.getPlayerList().getPlayer(hostId);
        if (player != null) {
            return player;
        }
        for (ServerLevel level : server.getAllLevels()) {
            Entity entity = level.getEntity(hostId);
            if (entity instanceof LivingEntity living) {
                return living;
            }
        }
        return null;
    }

    // ------------------------------------------------------------------
    // 区域分配与入口 carve
    // ------------------------------------------------------------------

    /** 分配区域：优先宿主坐标 ×4 所在网格单元；被占用则螺旋找最近空闲单元。 */
    private RegionBinding allocateRegion(MinecraftServer server, ServerLevel intestine, LivingEntity host) {
        int mx = Mth.floor(host.getX() * IntestineDimension.SCALE);
        int my = Mth.floor(host.getY() * IntestineDimension.SCALE);
        int mz = Mth.floor(host.getZ() * IntestineDimension.SCALE);
        int rx = Math.floorDiv(mx, IntestineDimension.REGION_SIZE);
        int rz = Math.floorDiv(mz, IntestineDimension.REGION_SIZE);
        if (regionOwners.containsKey(IntestineDimension.packRegion(rx, rz))) {
            long free = findFreeRegion(rx, rz);
            rx = IntestineDimension.regionX(free);
            rz = IntestineDimension.regionZ(free);
        }
        // 入口 = 区域原点 + ×4 坐标的区域内局部偏移（自然单元时严格等于 ×4 坐标）
        int ex = rx * IntestineDimension.REGION_SIZE + Math.floorMod(mx, IntestineDimension.REGION_SIZE);
        int ez = rz * IntestineDimension.REGION_SIZE + Math.floorMod(mz, IntestineDimension.REGION_SIZE);
        int ey = Mth.clamp(my, intestine.getMinBuildHeight() + 8, intestine.getMaxBuildHeight() - 8);
        return new RegionBinding(rx, rz, ex + 0.5D, ey, ez + 0.5D,
                host.level().dimension().location().toString(),
                host.getX(), host.getY(), host.getZ());
    }

    /** 从 (rx,rz) 向外螺旋搜索第一个空闲区域。 */
    private long findFreeRegion(int rx, int rz) {
        for (int ring = 1; ring <= 64; ring++) {
            for (int dx = -ring; dx <= ring; dx++) {
                for (int dz = -ring; dz <= ring; dz++) {
                    if (Math.max(Math.abs(dx), Math.abs(dz)) != ring) {
                        continue;
                    }
                    long key = IntestineDimension.packRegion(rx + dx, rz + dz);
                    if (!regionOwners.containsKey(key)) {
                        return key;
                    }
                }
            }
        }
        return IntestineDimension.packRegion(rx, rz);
    }

    /**
     * 首次分配区域时 carve 入口：半径 3 腔室 + 1×1 垂直竖井到主隧道高度 +
     * 3 宽水平走廊接到肠腔中心线。之后复用，不再重复 carve。
     */
    private void carveEntry(ServerLevel level, RegionBinding binding) {
        BlockState air = Blocks.AIR.defaultBlockState();
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        int ex = Mth.floor(binding.entryX);
        int ey = Mth.floor(binding.entryY);
        int ez = Mth.floor(binding.entryZ);
        // 入口腔室（球形）
        for (int dx = -3; dx <= 3; dx++) {
            for (int dy = -3; dy <= 3; dy++) {
                for (int dz = -3; dz <= 3; dz++) {
                    if (dx * dx + dy * dy + dz * dz <= 9) {
                        level.setBlock(cursor.set(ex + dx, ey + dy, ez + dz), air, 3);
                    }
                }
            }
        }
        // 垂直竖井（1×1，配合缓降滑落）
        int from = Math.min(ey, IntestineDimension.TUNNEL_Y);
        int to = Math.max(ey, IntestineDimension.TUNNEL_Y);
        for (int y = from; y <= to; y++) {
            level.setBlock(cursor.set(ex, y, ez), air, 3);
        }
        // 水平连接走廊：竖井底 -> 同 x 处肠腔中心线（3 宽 3 高）
        int lx = Math.floorMod(ex, IntestineDimension.REGION_SIZE);
        int centerZ = binding.rz * IntestineDimension.REGION_SIZE
                + Mth.floor(IntestineDimension.tunnelCenterZ(lx));
        int step = centerZ >= ez ? 1 : -1;
        for (int z = ez; z != centerZ + step; z += step) {
            for (int dx = -1; dx <= 1; dx++) {
                for (int dy = 0; dy <= 2; dy++) {
                    level.setBlock(cursor.set(ex + dx, IntestineDimension.TUNNEL_Y + dy, z), air, 3);
                }
            }
        }
    }

    // ------------------------------------------------------------------
    // 持久化
    // ------------------------------------------------------------------

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        ListTag hostList = new ListTag();
        for (Map.Entry<UUID, RegionBinding> entry : hosts.entrySet()) {
            CompoundTag nbt = new CompoundTag();
            nbt.putUUID("Host", entry.getKey());
            RegionBinding b = entry.getValue();
            nbt.putInt("RX", b.rx);
            nbt.putInt("RZ", b.rz);
            nbt.putDouble("EX", b.entryX);
            nbt.putDouble("EY", b.entryY);
            nbt.putDouble("EZ", b.entryZ);
            nbt.putString("ReturnDim", b.returnDim);
            nbt.putDouble("ReturnX", b.returnX);
            nbt.putDouble("ReturnY", b.returnY);
            nbt.putDouble("ReturnZ", b.returnZ);
            hostList.add(nbt);
        }
        tag.put("Hosts", hostList);
        ListTag intruderList = new ListTag();
        for (Map.Entry<UUID, UUID> entry : intruders.entrySet()) {
            CompoundTag nbt = new CompoundTag();
            nbt.putUUID("Intruder", entry.getKey());
            nbt.putUUID("Host", entry.getValue());
            intruderList.add(nbt);
        }
        tag.put("Intruders", intruderList);
        return tag;
    }

    public static IntestineManager load(CompoundTag tag, HolderLookup.Provider registries) {
        IntestineManager manager = new IntestineManager();
        ListTag hostList = tag.getList("Hosts", Tag.TAG_COMPOUND);
        for (int i = 0; i < hostList.size(); i++) {
            CompoundTag nbt = hostList.getCompound(i);
            UUID hostId = nbt.getUUID("Host");
            RegionBinding b = new RegionBinding(
                    nbt.getInt("RX"), nbt.getInt("RZ"),
                    nbt.getDouble("EX"), nbt.getDouble("EY"), nbt.getDouble("EZ"),
                    nbt.getString("ReturnDim"),
                    nbt.getDouble("ReturnX"), nbt.getDouble("ReturnY"), nbt.getDouble("ReturnZ"));
            manager.hosts.put(hostId, b);
            manager.regionOwners.put(IntestineDimension.packRegion(b.rx, b.rz), hostId);
        }
        ListTag intruderList = tag.getList("Intruders", Tag.TAG_COMPOUND);
        for (int i = 0; i < intruderList.size(); i++) {
            CompoundTag nbt = intruderList.getCompound(i);
            manager.intruders.put(nbt.getUUID("Intruder"), nbt.getUUID("Host"));
        }
        return manager;
    }

    /** 宿主区域绑定：区域网格坐标、肠道入口坐标、进入时宿主所在维度与位置。 */
    private static final class RegionBinding {
        final int rx;
        final int rz;
        final double entryX;
        final double entryY;
        final double entryZ;
        final String returnDim;
        final double returnX;
        final double returnY;
        final double returnZ;

        RegionBinding(int rx, int rz, double entryX, double entryY, double entryZ,
                      String returnDim, double returnX, double returnY, double returnZ) {
            this.rx = rx;
            this.rz = rz;
            this.entryX = entryX;
            this.entryY = entryY;
            this.entryZ = entryZ;
            this.returnDim = returnDim;
            this.returnX = returnX;
            this.returnY = returnY;
            this.returnZ = returnZ;
        }
    }
}
