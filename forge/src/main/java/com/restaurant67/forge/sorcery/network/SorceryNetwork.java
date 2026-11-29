package com.restaurant67.forge.sorcery.network;

import com.restaurant67.common.R67Constants;
import com.restaurant67.forge.sorcery.SorceryActionHandler;
import com.restaurant67.forge.sorcery.SorceryPlayerData;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;

import java.util.List;
import java.util.Optional;

/**
 * 奇异法术模块自有网络通道（SimpleChannel，不改共享 R67Network）。
 */
public final class SorceryNetwork {

    private static final String PROTOCOL_VERSION = "1";

    private static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(
            new ResourceLocation(R67Constants.MOD_ID, "sorcery"),
            () -> PROTOCOL_VERSION,
            PROTOCOL_VERSION::equals,
            PROTOCOL_VERSION::equals);

    private static boolean registered;

    private SorceryNetwork() {
    }

    /** 在模组构造阶段注册数据包（客户端与服务端都会执行）。 */
    public static void register() {
        if (registered) {
            return;
        }
        registered = true;
        // 服务器 -> 客户端：GUI 上下文（打开/刷新菜单）
        CHANNEL.registerMessage(0, SorceryContextPacket.class,
                SorceryContextPacket::encode,
                SorceryContextPacket::decode,
                SorceryContextPacket::handle,
                Optional.of(NetworkDirection.PLAY_TO_CLIENT));
        // 客户端 -> 服务器：GUI 动作选择
        CHANNEL.registerMessage(1, SorceryActionPacket.class,
                SorceryActionPacket::encode,
                SorceryActionPacket::decode,
                SorceryActionPacket::handle,
                Optional.of(NetworkDirection.PLAY_TO_SERVER));
    }

    /** 客户端向服务器发送 GUI 动作。 */
    public static void sendToServer(SorceryActionPacket packet) {
        CHANNEL.sendToServer(packet);
    }

    /** 向单个玩家下发 GUI 上下文（打开或刷新菜单）。 */
    public static void sendContextTo(ServerPlayer player) {
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), buildContext(player));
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
