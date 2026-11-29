package com.restaurant67.forge.tyrancy.network;

import com.restaurant67.common.R67Constants;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;

import java.util.Optional;

/**
 * 横行霸道模块自有网络通道（SimpleChannel，不改共享 R67Network）。
 */
public final class TyrannyNetwork {

    private static final String PROTOCOL_VERSION = "1";

    private static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(
            new ResourceLocation(R67Constants.MOD_ID, "tyranny"),
            () -> PROTOCOL_VERSION,
            PROTOCOL_VERSION::equals,
            PROTOCOL_VERSION::equals);

    private static boolean registered;

    private TyrannyNetwork() {
    }

    /** 在模组构造阶段注册数据包（客户端与服务端都会执行）。 */
    public static void register() {
        if (registered) {
            return;
        }
        registered = true;
        // 服务器 -> 客户端：视角附身相机绑定/还原
        CHANNEL.registerMessage(0, TyrannyViewPacket.class,
                TyrannyViewPacket::encode,
                TyrannyViewPacket::decode,
                TyrannyViewPacket::handle,
                Optional.of(NetworkDirection.PLAY_TO_CLIENT));
    }

    /**
     * 向单个玩家下发视角包。entityId=-1 表示相机还原为自己。
     *
     * <p>假玩家（FakePlayer）没有真实网络通道，发包会 NPE，直接跳过。
     */
    public static void sendView(ServerPlayer player, int entityId, int perspective) {
        if (player instanceof FakePlayer || player.connection == null) {
            return;
        }
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> player),
                new TyrannyViewPacket(entityId, perspective));
    }
}
