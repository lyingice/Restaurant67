package com.restaurant67.neoforge.station;

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

/**
 * 饥饿站台模块自带网络通道（NeoForge CustomPacketPayload）。不修改共享 R67Network。
 * lead 集成时把 {@link #register(RegisterPayloadHandlersEvent)} 接入 MOD 总线。
 */
public final class StationNetwork {

    /** 网络协议版本；两端不一致时 NeoForge 会拒绝连接。 */
    private static final String PROTOCOL_VERSION = "1";

    private StationNetwork() {
    }

    /** 注册数据包（客户端与服务端都会执行）。 */
    public static void register(RegisterPayloadHandlersEvent event) {
        event.registrar(PROTOCOL_VERSION)
                .playToClient(StationSyncPacket.TYPE, StationSyncPacket.STREAM_CODEC, StationSyncPacket::handle);
    }

    /** 向单个玩家下发其站台状态。 */
    public static void syncTo(ServerPlayer player) {
        MinecraftServer server = player.getServer();
        if (server == null) {
            return;
        }
        PacketDistributor.sendToPlayer(player, collect(server, player));
    }

    /** 向该维度所有玩家广播各自状态。 */
    public static void syncDimension(ServerLevel level) {
        for (ServerPlayer player : level.players()) {
            syncTo(player);
        }
    }

    /** 汇总玩家所在站台状态；不在站台时 inStation=false。 */
    private static StationSyncPacket collect(MinecraftServer server, ServerPlayer player) {
        StationManager manager = StationManager.get(server);
        StationManager.StationState state = manager.findStateFor(player.getUUID());
        if (state == null) {
            return new StationSyncPacket(false, 0, StationTower.FLOORS, 0, 0, 0L);
        }
        StationManager.Captured record = state.captured.get(player.getUUID());
        int floor = record != null ? record.floor : 0;
        return new StationSyncPacket(true, floor, StationTower.FLOORS,
                state.platformFloor, state.grid.foodCount(), state.endTick);
    }
}
