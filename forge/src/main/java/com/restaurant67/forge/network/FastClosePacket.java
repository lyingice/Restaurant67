package com.restaurant67.forge.network;

import com.restaurant67.forge.R67DebugCommands;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/**
 * 客户端 -> 服务器：快速收起当前玩家的所有领域（30 倍完整度下降速度）。
 *
 * <p>由右 Alt 快捷键触发；服务端收到后对发送者执行一次 fastCloseAll。
 */
public class FastClosePacket {

    public FastClosePacket() {
    }

    public static void encode(FastClosePacket packet, FriendlyByteBuf buf) {
        // 空包：没有负载
    }

    public static FastClosePacket decode(FriendlyByteBuf buf) {
        return new FastClosePacket();
    }

    public static void handle(FastClosePacket packet, Supplier<NetworkEvent.Context> ctx) {
        NetworkEvent.Context context = ctx.get();
        context.enqueueWork(() -> {
            ServerPlayer player = context.getSender();
            if (player != null) {
                R67DebugCommands.fastCloseAll(player);
            }
        });
        context.setPacketHandled(true);
    }
}
