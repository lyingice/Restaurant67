package com.restaurant67.forge.intestine;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.network.NetworkEvent;

import java.util.UUID;
import java.util.function.Supplier;

/**
 * 服务器 -> 客户端：肠道进入/退出状态同步。
 *
 * <p>客户端只缓存状态；TODO(tyranny): lead 的视角切换/相机绑定功能读取
 * {@link #clientInside} / {@link #clientHostName} 决定 HUD 与相机行为。
 */
public final class IntestineStatePacket {

    /** 客户端缓存：当前是否身处肠道（仅客户端写入）。 */
    public static volatile boolean clientInside;
    /** 客户端缓存：当前宿主名（仅客户端写入）。 */
    public static volatile String clientHostName = "";

    private final boolean inside;
    private final boolean hasHost;
    private final UUID host;
    private final String hostName;

    public IntestineStatePacket(boolean inside, UUID host, String hostName) {
        this.inside = inside;
        this.hasHost = host != null;
        this.host = host;
        this.hostName = hostName == null ? "" : hostName;
    }

    public static void encode(IntestineStatePacket packet, FriendlyByteBuf buf) {
        buf.writeBoolean(packet.inside);
        buf.writeBoolean(packet.hasHost);
        if (packet.hasHost) {
            buf.writeUUID(packet.host);
        }
        buf.writeUtf(packet.hostName, 128);
    }

    public static IntestineStatePacket decode(FriendlyByteBuf buf) {
        boolean inside = buf.readBoolean();
        UUID host = buf.readBoolean() ? buf.readUUID() : null;
        String name = buf.readUtf(128);
        return new IntestineStatePacket(inside, host, name);
    }

    public static void handle(IntestineStatePacket packet, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> {
            clientInside = packet.inside;
            clientHostName = packet.hostName;
        });
        ctx.get().setPacketHandled(true);
    }
}
