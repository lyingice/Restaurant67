package com.restaurant67.forge.network;

import com.restaurant67.common.DomainState;
import com.restaurant67.common.R67Constants;
import com.restaurant67.forge.DomainManager;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * 领域同步网络通道。
 *
 * <p>服务端在 deploy/collapse 后向该维度玩家广播全量快照，玩家登录/换维度/重生时
 * 也发送全量；客户端仅接收，用于结界覆层渲染。
 */
public final class R67Network {

    /** 协议版本：v2 新增客户端坐姿学习 C2S 包。 */
    private static final String PROTOCOL_VERSION = "2";

    private static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(
            new ResourceLocation(R67Constants.MOD_ID, "domain_sync"),
            () -> PROTOCOL_VERSION,
            PROTOCOL_VERSION::equals,
            PROTOCOL_VERSION::equals);

    private static boolean registered;

    private R67Network() {
    }

    /** 在模组构造阶段注册数据包（客户端与服务端都会执行）。 */
    public static void register() {
        if (registered) {
            return;
        }
        registered = true;
        CHANNEL.registerMessage(0, DomainSyncPacket.class,
                DomainSyncPacket::encode,
                DomainSyncPacket::decode,
                DomainSyncPacket::handle,
                Optional.of(NetworkDirection.PLAY_TO_CLIENT));
        // 客户端 -> 服务器：实体类型级坐姿学习
        CHANNEL.registerMessage(1, SitLearnPacket.class,
                SitLearnPacket::encode,
                SitLearnPacket::decode,
                SitLearnPacket::handle,
                Optional.of(NetworkDirection.PLAY_TO_SERVER));
    }

    /** 客户端向服务器发送坐姿类型学习结果。 */
    public static void sendToServer(SitLearnPacket packet) {
        CHANNEL.sendToServer(packet);
    }

    /** 向单个玩家发送全量领域快照（登录/换维度/重生）。 */
    public static void syncFullTo(ServerPlayer player) {
        MinecraftServer server = player.getServer();
        if (server == null) {
            return;
        }
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), collect(server));
    }

    /** 向该维度的所有玩家广播全量快照（deploy/collapse 后调用）。 */
    public static void syncDimension(ServerLevel level) {
        MinecraftServer server = level.getServer();
        DomainSyncPacket packet = collect(server);
        for (ServerPlayer player : level.players()) {
            CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), packet);
        }
    }

    /** 汇总所有维度的活跃领域；领域数量很小，直接构造列表即可。 */
    private static DomainSyncPacket collect(MinecraftServer server) {
        List<DomainSyncPacket.DomainEntry> entries = new ArrayList<>();
        for (ServerLevel level : server.getAllLevels()) {
            for (DomainState state : DomainManager.get(level).activeDomains()) {
                entries.add(new DomainSyncPacket.DomainEntry(
                        state.dimension, state.cx, state.cy, state.cz,
                        state.radius, state.open, state.endTick));
            }
        }
        return new DomainSyncPacket(entries);
    }
}
