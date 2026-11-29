package com.restaurant67.neoforge.intestine;

import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

import java.util.UUID;

/**
 * 肠道模块自带网络通道（NeoForge CustomPacketPayload 实现，不触碰共享 R67Network）。
 *
 * <p>服务器 -> 客户端：进入/退出肠道时下发状态，供 tyranny 视角切换等后续功能读取。
 */
public final class IntestineNetwork {

    /** 网络协议版本（与 Forge 侧语义一致）。 */
    private static final String PROTOCOL_VERSION = "1";

    private IntestineNetwork() {
    }

    /** 模组构造阶段注册数据包（客户端与服务端都会执行）。 */
    public static void register(RegisterPayloadHandlersEvent event) {
        event.registrar(PROTOCOL_VERSION)
                .playToClient(IntestineStatePacket.TYPE, IntestineStatePacket.STREAM_CODEC,
                        IntestineStatePacket::handle);
    }

    /** 向单个玩家下发肠道状态。host 可为 null（退出时）。 */
    public static void sendState(ServerPlayer player, boolean inside, UUID host, String hostName) {
        PacketDistributor.sendToPlayer(player, new IntestineStatePacket(inside, host, hostName));
    }
}
