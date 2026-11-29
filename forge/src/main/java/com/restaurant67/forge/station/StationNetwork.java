package com.restaurant67.forge.station;

import com.restaurant67.common.R67Constants;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;

import java.util.Optional;

/**
 * 饥饿站台模块自带网络通道（SimpleChannel）。不修改共享 R67Network。
 * lead 集成时在模组构造阶段调用 {@link #register()}。
 */
public final class StationNetwork {

    private static final String PROTOCOL_VERSION = "1";

    private static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(
            new ResourceLocation(R67Constants.MOD_ID, "station_sync"),
            () -> PROTOCOL_VERSION,
            PROTOCOL_VERSION::equals,
            PROTOCOL_VERSION::equals);

    private static boolean registered;

    private StationNetwork() {
    }

    /** 注册数据包（客户端与服务端都会执行）。 */
    public static void register() {
        if (registered) {
            return;
        }
        registered = true;
        CHANNEL.registerMessage(0, StationSyncPacket.class,
                StationSyncPacket::encode,
                StationSyncPacket::decode,
                StationSyncPacket::handle,
                Optional.of(NetworkDirection.PLAY_TO_CLIENT));
    }

    /** 向单个玩家下发其站台状态。 */
    public static void syncTo(ServerPlayer player) {
        MinecraftServer server = player.getServer();
        if (server == null) {
            return;
        }
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), collect(server, player));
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
