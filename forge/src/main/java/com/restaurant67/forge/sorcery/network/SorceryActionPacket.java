package com.restaurant67.forge.sorcery.network;

import com.restaurant67.forge.sorcery.SorceryActionHandler;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/**
 * 客户端 -> 服务器：GUI 动作选择（传送门/坐标保存/加速消化/领域展开/站台专属）。
 * 服务端在 SorceryActionHandler 中统一校验并执行。
 */
public final class SorceryActionPacket {

    public static final int OPEN_PORTAL = 0;
    public static final int SAVE_POS = 1;
    public static final int DELETE_POS = 2;
    public static final int DIGEST = 3;
    public static final int DEPLOY_CLOSED = 4;
    public static final int DEPLOY_OPEN = 5;
    public static final int STATION_FLOOR = 6;
    public static final int STATION_FOOD = 7;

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

    public static void encode(SorceryActionPacket packet, FriendlyByteBuf buf) {
        buf.writeVarInt(packet.action);
        buf.writeDouble(packet.x);
        buf.writeDouble(packet.y);
        buf.writeDouble(packet.z);
        buf.writeUtf(packet.dimension, 64);
        buf.writeUtf(packet.name, 32);
        buf.writeVarInt(packet.floor);
    }

    public static SorceryActionPacket decode(FriendlyByteBuf buf) {
        return new SorceryActionPacket(
                buf.readVarInt(),
                buf.readDouble(), buf.readDouble(), buf.readDouble(),
                buf.readUtf(64), buf.readUtf(32),
                buf.readVarInt());
    }

    public static void handle(SorceryActionPacket packet, Supplier<NetworkEvent.Context> supplier) {
        NetworkEvent.Context context = supplier.get();
        // 仅处理服务端收到的 C2S 包；无发送者（客户端误收）直接忽略
        if (context.getDirection() == NetworkDirection.PLAY_TO_SERVER
                && context.getSender() != null) {
            ServerPlayer sender = context.getSender();
            context.enqueueWork(() -> SorceryActionHandler.handle(sender, packet));
        }
        context.setPacketHandled(true);
    }
}
