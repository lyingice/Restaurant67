package com.restaurant67.neoforge.tyrancy.network;

import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

/**
 * 横行霸道模块自有网络通道（SimpleChannel，不改共享 R67Network）。
 */
public final class TyrannyNetwork {

    /** 网络协议版本：两端不一致时 NeoForge 会拒绝连接。 */
    private static final String PROTOCOL_VERSION = "1";

    private TyrannyNetwork() {
    }

    /** 在模组构造阶段注册数据包（客户端与服务端都会执行）。 */
    public static void register(RegisterPayloadHandlersEvent event) {
        event.registrar(PROTOCOL_VERSION)
                // 服务器 -> 客户端：视角附身相机绑定/还原
                .playToClient(TyrannyViewPacket.TYPE, TyrannyViewPacket.STREAM_CODEC,
                        TyrannyViewPacket::handle);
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
        PacketDistributor.sendToPlayer(player, new TyrannyViewPacket(entityId, perspective));
    }
}
