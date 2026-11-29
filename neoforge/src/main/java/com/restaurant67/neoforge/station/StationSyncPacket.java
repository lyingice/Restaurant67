package com.restaurant67.neoforge.station;

import com.restaurant67.common.R67Constants;
import com.restaurant67.neoforge.station.client.ClientStationCache;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/**
 * 服务器 -> 客户端：玩家所在站台的状态快照（CustomPacketPayload 实现）。
 */
public final class StationSyncPacket implements CustomPacketPayload {

    /** NeoForge 1.21.1 网络负载类型标识。 */
    public static final CustomPacketPayload.Type<StationSyncPacket> TYPE = new CustomPacketPayload.Type<>(
            ResourceLocation.fromNamespaceAndPath(R67Constants.MOD_ID, "station_sync"));

    /** 播放阶段编解码器。 */
    public static final StreamCodec<RegistryFriendlyByteBuf, StationSyncPacket> STREAM_CODEC =
            StreamCodec.of(StationSyncPacket::encode, StationSyncPacket::decode);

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

    @Override
    public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void encode(RegistryFriendlyByteBuf buf, StationSyncPacket packet) {
        buf.writeBoolean(packet.inStation);
        buf.writeVarInt(packet.floor);
        buf.writeVarInt(packet.floors);
        buf.writeVarInt(packet.platformFloor);
        buf.writeVarInt(packet.foodCount);
        buf.writeLong(packet.endTick);
    }

    public static StationSyncPacket decode(RegistryFriendlyByteBuf buf) {
        return new StationSyncPacket(buf.readBoolean(), buf.readVarInt(), buf.readVarInt(),
                buf.readVarInt(), buf.readVarInt(), buf.readLong());
    }

    /** 客户端处理：仅在客户端分发时触碰客户端缓存类。 */
    public static void handle(StationSyncPacket packet, IPayloadContext context) {
        if (FMLEnvironment.dist.isClient()) {
            context.enqueueWork(() -> ClientStationCache.accept(packet.inStation, packet.floor, packet.floors,
                    packet.platformFloor, packet.foodCount, packet.endTick));
        }
    }
}
