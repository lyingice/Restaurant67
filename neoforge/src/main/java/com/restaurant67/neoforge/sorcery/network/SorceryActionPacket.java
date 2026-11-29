package com.restaurant67.neoforge.sorcery.network;

import com.restaurant67.common.R67Constants;
import com.restaurant67.neoforge.sorcery.SorceryActionHandler;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/**
 * 客户端 -> 服务器：GUI 动作选择（传送门/坐标保存/加速消化/领域展开/站台专属）。
 * 服务端在 SorceryActionHandler 中统一校验并执行。
 */
public final class SorceryActionPacket implements CustomPacketPayload {

    public static final int OPEN_PORTAL = 0;
    public static final int SAVE_POS = 1;
    public static final int DELETE_POS = 2;
    public static final int DIGEST = 3;
    public static final int DEPLOY_CLOSED = 4;
    public static final int DEPLOY_OPEN = 5;
    public static final int STATION_FLOOR = 6;
    public static final int STATION_FOOD = 7;

    /** NeoForge 1.21.1 网络负载类型标识。 */
    public static final CustomPacketPayload.Type<SorceryActionPacket> TYPE =
            new CustomPacketPayload.Type<>(
                    ResourceLocation.fromNamespaceAndPath(R67Constants.MOD_ID, "sorcery_action"));

    /** 播放阶段编解码器。 */
    public static final StreamCodec<RegistryFriendlyByteBuf, SorceryActionPacket> STREAM_CODEC =
            StreamCodec.of(SorceryActionPacket::encode, SorceryActionPacket::decode);

    private final int action;
    private final double x;
    private final double y;
    private final double z;
    private final String dimension;
    private final String name;
    private final int floor;

    public SorceryActionPacket(int action, double x, double y, double z,
                               String dimension, String name, int floor) {
        this.action = action;
        this.x = x;
        this.y = y;
        this.z = z;
        this.dimension = dimension;
        this.name = name;
        this.floor = floor;
    }

    public int action() {
        return action;
    }

    public double x() {
        return x;
    }

    public double y() {
        return y;
    }

    public double z() {
        return z;
    }

    public String dimension() {
        return dimension;
    }

    public String name() {
        return name;
    }

    public int floor() {
        return floor;
    }

    @Override
    public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void encode(RegistryFriendlyByteBuf buf, SorceryActionPacket packet) {
        buf.writeVarInt(packet.action);
        buf.writeDouble(packet.x);
        buf.writeDouble(packet.y);
        buf.writeDouble(packet.z);
        buf.writeUtf(packet.dimension, 64);
        buf.writeUtf(packet.name, 32);
        buf.writeVarInt(packet.floor);
    }

    public static SorceryActionPacket decode(RegistryFriendlyByteBuf buf) {
        return new SorceryActionPacket(
                buf.readVarInt(),
                buf.readDouble(), buf.readDouble(), buf.readDouble(),
                buf.readUtf(64), buf.readUtf(32),
                buf.readVarInt());
    }

    /** 服务端处理：只接受客户端 -> 服务端方向，主线程校验并执行。 */
    public static void handle(SorceryActionPacket packet, IPayloadContext context) {
        if (context.flow() == PacketFlow.SERVERBOUND) {
            context.enqueueWork(() -> {
                if (context.player() instanceof ServerPlayer sender) {
                    SorceryActionHandler.handle(sender, packet);
                }
            });
        }
    }
}
