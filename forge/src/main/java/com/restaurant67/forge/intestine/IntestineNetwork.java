package com.restaurant67.forge.intestine;

import com.restaurant67.common.R67Constants;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;

import java.util.Optional;
import java.util.UUID;

/**
 * 肠道模块自带网络通道（不触碰共享 R67Network）。
 *
 * <p>服务器 -> 客户端：进入/退出肠道时下发状态，供 tyranny 视角切换等后续功能读取。
 */
public final class IntestineNetwork {

    private static final String PROTOCOL_VERSION = "1";

    private static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(
            new ResourceLocation(R67Constants.MOD_ID, "intestine_sync"),
            () -> PROTOCOL_VERSION,
            PROTOCOL_VERSION::equals,
            PROTOCOL_VERSION::equals);

    private static boolean registered;

    private IntestineNetwork() {
    }

    /** 模组构造阶段注册（客户端与服务端都会执行）。 */
    public static void register() {
        if (registered) {
            return;
        }
        registered = true;
        CHANNEL.registerMessage(0, IntestineStatePacket.class,
                IntestineStatePacket::encode,
                IntestineStatePacket::decode,
                IntestineStatePacket::handle,
                Optional.of(NetworkDirection.PLAY_TO_CLIENT));
    }

    /** 向单个玩家下发肠道状态。host 可为 null（退出时）。 */
    public static void sendState(ServerPlayer player, boolean inside, UUID host, String hostName) {
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> player),
                new IntestineStatePacket(inside, host, hostName));
    }
}
