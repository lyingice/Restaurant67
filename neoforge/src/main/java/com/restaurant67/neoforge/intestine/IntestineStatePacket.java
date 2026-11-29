package com.restaurant67.neoforge.intestine;

import com.restaurant67.common.R67Constants;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.UUID;

/**
 * 服务器 -> 客户端：肠道进入/退出状态同步。
 *
 * <p>客户端只缓存状态；TODO(tyranny): lead 的视角切换/相机绑定功能读取
 * {@link #clientInside} / {@link #clientHostName} 决定 HUD 与相机行为。
 */
public final class IntestineStatePacket implements CustomPacketPayload {

    /** 客户端缓存：当前是否身处肠道（仅客户端写入）。 */
    public static volatile boolean clientInside;
    /** 客户端缓存：当前宿主名（仅客户端写入）。 */
    public static volatile String clientHostName = "";

    /** NeoForge 1.21.1 网络负载类型标识。 */
    public static final CustomPacketPayload.Type<IntestineStatePacket> TYPE =
            new CustomPacketPayload.Type<>(
                    ResourceLocation.fromNamespaceAndPath(R67Constants.MOD_ID, "intestine_state"));

    /** 播放阶段编解码器。 */
    public static final StreamCodec<RegistryFriendlyByteBuf, IntestineStatePacket> STREAM_CODEC =
            StreamCodec.of(IntestineStatePacket::encode, IntestineStatePacket::decode);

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

    @Override
    public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void encode(RegistryFriendlyByteBuf buf, IntestineStatePacket packet) {
        buf.writeBoolean(packet.inside);
        buf.writeBoolean(packet.hasHost);
        if (packet.hasHost) {
            buf.writeUUID(packet.host);
        }
        buf.writeUtf(packet.hostName, 128);
    }

    public static IntestineStatePacket decode(RegistryFriendlyByteBuf buf) {
        boolean inside = buf.readBoolean();
        UUID host = buf.readBoolean() ? buf.readUUID() : null;
        String name = buf.readUtf(128);
        return new IntestineStatePacket(inside, host, name);
    }

    /** Registrar 已把处理调度到主线程；只写静态缓存，不触碰任何客户端专属类。 */
    public static void handle(IntestineStatePacket packet, IPayloadContext context) {
        context.enqueueWork(() -> {
            clientInside = packet.inside;
            clientHostName = packet.hostName;
        });
    }
}
