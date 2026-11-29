package com.restaurant67.neoforge.sorcery;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * 奇异法术玩家数据（统一存 overworld，照抄 DomainManager 冷却思路）：
 * 传送门冷却（60 秒，退出重连仍有效）+ 保存的坐标备选（持久化）。
 */
public final class SorceryPlayerData extends SavedData {

    private static final String DATA_NAME = "restaurant67_sorcery_players";
    private static final String TAG_PLAYERS = "Players";

    /** 传送门冷却（tick）：1200 = 60 秒。 */
    public static final int PORTAL_COOLDOWN_TICKS = 1200;
    /** 每玩家最多保存的坐标备选数。 */
    public static final int MAX_SAVED_POS = 6;

    /** owner UUID -> 冷却截止（overworld gameTime）。 */
    private final Map<UUID, Long> portalCooldownUntil = new HashMap<>();
    /** owner UUID -> 坐标备选列表。 */
    private final Map<UUID, List<SavedPos>> savedPos = new HashMap<>();

    public SorceryPlayerData() {
    }

    /** 取（或创建）overworld 上的玩家数据（1.21.1 使用 SavedData.Factory）。 */
    public static SorceryPlayerData get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(
                new SavedData.Factory<>(SorceryPlayerData::new, SorceryPlayerData::load, null),
                DATA_NAME);
    }

    public static SorceryPlayerData get(ServerLevel level) {
        return get(level.getServer());
    }

    /** 传送门冷却剩余 tick。 */
    public long portalRemainingTicks(ServerPlayer player) {
        Long until = portalCooldownUntil.get(player.getUUID());
        if (until == null || player.getServer() == null) {
            return 0L;
        }
        return Math.max(0L, until - player.getServer().overworld().getGameTime());
    }

    public boolean portalReady(ServerPlayer player) {
        return portalRemainingTicks(player) <= 0L;
    }

    /** 记录一次传送门开启，进入 60 秒冷却。 */
    public void markPortalUsed(ServerPlayer player) {
        MinecraftServer server = player.getServer();
        if (server == null) {
            return;
        }
        portalCooldownUntil.put(player.getUUID(),
                server.overworld().getGameTime() + PORTAL_COOLDOWN_TICKS);
        setDirty();
    }

    public List<SavedPos> positions(ServerPlayer player) {
        return new ArrayList<>(savedPos.getOrDefault(player.getUUID(), List.of()));
    }

    /** 保存坐标备选（同名覆盖）。达到上限返回 false。 */
    public boolean addPosition(ServerPlayer player, SavedPos pos) {
        List<SavedPos> list = savedPos.computeIfAbsent(player.getUUID(), k -> new ArrayList<>());
        for (int i = 0; i < list.size(); i++) {
            if (list.get(i).name().equals(pos.name())) {
                list.set(i, pos);
                setDirty();
                return true;
            }
        }
        if (list.size() >= MAX_SAVED_POS) {
            return false;
        }
        list.add(pos);
        setDirty();
        return true;
    }

    public boolean removePosition(ServerPlayer player, String name) {
        List<SavedPos> list = savedPos.get(player.getUUID());
        if (list == null) {
            return false;
        }
        boolean removed = list.removeIf(p -> p.name().equals(name));
        if (removed) {
            setDirty();
        }
        return removed;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        ListTag list = new ListTag();
        Set<UUID> ids = new HashSet<>(portalCooldownUntil.keySet());
        ids.addAll(savedPos.keySet());
        for (UUID id : ids) {
            CompoundTag entry = new CompoundTag();
            entry.putUUID("Id", id);
            entry.putLong("PortalUntil", portalCooldownUntil.getOrDefault(id, 0L));
            ListTag posList = new ListTag();
            for (SavedPos pos : savedPos.getOrDefault(id, List.of())) {
                CompoundTag p = new CompoundTag();
                p.putString("Name", pos.name());
                p.putString("Dim", pos.dimension());
                p.putDouble("X", pos.x());
                p.putDouble("Y", pos.y());
                p.putDouble("Z", pos.z());
                posList.add(p);
            }
            entry.put("Pos", posList);
            list.add(entry);
        }
        tag.put(TAG_PLAYERS, list);
        return tag;
    }

    public static SorceryPlayerData load(CompoundTag tag, HolderLookup.Provider registries) {
        SorceryPlayerData data = new SorceryPlayerData();
        ListTag list = tag.getList(TAG_PLAYERS, Tag.TAG_COMPOUND);
        for (int i = 0; i < list.size(); i++) {
            CompoundTag entry = list.getCompound(i);
            UUID id = entry.getUUID("Id");
            long until = entry.getLong("PortalUntil");
            if (until > 0L) {
                data.portalCooldownUntil.put(id, until);
            }
            ListTag posList = entry.getList("Pos", Tag.TAG_COMPOUND);
            List<SavedPos> positions = new ArrayList<>();
            for (int j = 0; j < posList.size() && j < MAX_SAVED_POS; j++) {
                CompoundTag p = posList.getCompound(j);
                positions.add(new SavedPos(p.getString("Name"), p.getString("Dim"),
                        p.getDouble("X"), p.getDouble("Y"), p.getDouble("Z")));
            }
            if (!positions.isEmpty()) {
                data.savedPos.put(id, positions);
            }
        }
        return data;
    }

    /** 保存的坐标备选：名称 + 维度 + 坐标。 */
    public record SavedPos(String name, String dimension, double x, double y, double z) {
    }
}
