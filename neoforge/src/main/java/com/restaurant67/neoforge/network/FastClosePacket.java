package com.restaurant67.neoforge.network;

import com.restaurant67.common.R67Constants;
import com.restaurant67.neoforge.R67DebugCommands;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/**
 * 客户端 -> 服务器：快速收起当前玩家的所有领域（30 倍完整度下降速度）。
 *
 * <p>由右 Alt 快捷键触发；服务端收到后对发送者执行一次 fastCloseAll。
 */
public final class FastClosePacket implements CustomPacketPayload {

    public static final CustomPacketPayload.Type<FastClosePacket> TYPE = new CustomPacketPayload.Type<>(
            ResourceLocation.fromNamespaceAndPath(R67Constants.MOD_ID, "fast_close"));

    public static final StreamCodec<RegistryFriendlyByteBuf, FastClosePacket> STREAM_CODEC =
            StreamCodec.of(FastClosePacket::encode, FastClosePacket::decode);

    public FastClosePacket() {
    }

    @Override
    public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void encode(RegistryFriendlyByteBuf buf, FastClosePacket packet) {
        // 空包：没有负载
    }

    public static FastClosePacket decode(RegistryFriendlyByteBuf buf) {
        return new FastClosePacket();
    }

    /** 服务端处理：只对发送者生效。 */
    public static void handle(FastClosePacket packet, IPayloadContext context) {
        context.enqueueWork(() -> {
            ServerPlayer player = context.player() instanceof ServerPlayer sp ? sp : null;
            if (player != null) {
                R67DebugCommands.fastCloseAll(player);
            }
        });
    }
}
