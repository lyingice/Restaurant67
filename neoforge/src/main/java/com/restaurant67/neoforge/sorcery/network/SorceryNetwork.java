package com.restaurant67.neoforge.sorcery.network;

import com.restaurant67.neoforge.sorcery.SorceryActionHandler;
import com.restaurant67.neoforge.sorcery.SorceryPlayerData;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

import java.util.List;

/**
 * 奇异法术模块自有网络通道（CustomPacketPayload + StreamCodec，不改共享 R67Network）。
 */
public final class SorceryNetwork {

    /** 网络协议版本：两端不一致时 NeoForge 会拒绝连接。 */
    private static final String PROTOCOL_VERSION = "1";

    private SorceryNetwork() {
    }

    /** 在模组构造阶段注册数据包（客户端与服务端都会执行）。 */
    public static void register(RegisterPayloadHandlersEvent event) {
        event.registrar(PROTOCOL_VERSION)
                // 服务器 -> 客户端：GUI 上下文（打开/刷新菜单）
                .playToClient(SorceryContextPacket.TYPE, SorceryContextPacket.STREAM_CODEC,
                        SorceryContextPacket::handle)
                // 客户端 -> 服务器：GUI 动作选择
                .playToServer(SorceryActionPacket.TYPE, SorceryActionPacket.STREAM_CODEC,
                        SorceryActionPacket::handle);
    }

    /** 客户端向服务器发送 GUI 动作。 */
    public static void sendToServer(SorceryActionPacket packet) {
        PacketDistributor.sendToServer(packet);
    }

    /** 向单个玩家下发 GUI 上下文（打开或刷新菜单）。 */
    public static void sendContextTo(ServerPlayer player) {
        PacketDistributor.sendToPlayer(player, buildContext(player));
    }

    /** 汇总 GUI 上下文：站台情境 + 传送门冷却 + 坐标备选。 */
    public static SorceryContextPacket buildContext(ServerPlayer player) {
        MinecraftServer server = player.getServer();
        if (server == null) {
            return new SorceryContextPacket(false, 0, List.of());
        }
        SorceryPlayerData data = SorceryPlayerData.get(server);
        int cooldownSeconds = (int) Math.ceil(data.portalRemainingTicks(player) / 20.0D);
        return new SorceryContextPacket(
                SorceryActionHandler.isInStationContext(player),
                cooldownSeconds,
                data.positions(player));
    }
}
