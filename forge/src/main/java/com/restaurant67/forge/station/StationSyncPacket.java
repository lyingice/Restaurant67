package com.restaurant67.forge.station;

import com.restaurant67.forge.station.client.ClientStationCache;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/**
 * 服务器 -> 客户端：玩家所在站台的状态快照（楼层/平台楼层/食物份数/截止时间）。
 * 客户端仅接收，缓存供 HUD 与 sorcery GUI 条件显示使用。
 */
public final class StationSyncPacket {

    private final boolean inStation;
    private final int floor;
    private final int floors;
    private final int platformFloor;
    private final int foodCount;
    private final long endTick;

    public StationSyncPacket(boolean inStation, int floor, int floors,
                             int platformFloor, int foodCount, long endTick) {
        this.inStation = inStation;
        this.floor = floor;
        this.floors = floors;
        this.platformFloor = platformFloor;
        this.foodCount = foodCount;
        this.endTick = endTick;
    }

    public static void encode(StationSyncPacket packet, FriendlyByteBuf buf) {
        buf.writeBoolean(packet.inStation);
        buf.writeVarInt(packet.floor);
        buf.writeVarInt(packet.floors);
        buf.writeVarInt(packet.platformFloor);
        buf.writeVarInt(packet.foodCount);
        buf.writeLong(packet.endTick);
    }

    public static StationSyncPacket decode(FriendlyByteBuf buf) {
        return new StationSyncPacket(buf.readBoolean(), buf.readVarInt(), buf.readVarInt(),
                buf.readVarInt(), buf.readVarInt(), buf.readLong());
    }

    public static void handle(StationSyncPacket packet, Supplier<NetworkEvent.Context> supplier) {
        NetworkEvent.Context context = supplier.get();
        // DistExecutor 保证专用服务器不会加载客户端缓存类
        context.enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                () -> () -> ClientStationCache.accept(packet.inStation, packet.floor, packet.floors,
                        packet.platformFloor, packet.foodCount, packet.endTick)));
        context.setPacketHandled(true);
    }
}
