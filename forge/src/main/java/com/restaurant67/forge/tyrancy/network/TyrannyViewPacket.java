package com.restaurant67.forge.tyrancy.network;

import com.restaurant67.forge.tyrancy.client.TyrannyClientEvents;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/**
 * 服务器 -> 客户端：视角附身相机绑定。
 * entityId=宿主实体 id（-1 表示还原相机为自己）；perspective 0=第一人称 1=第三人称背面。
 */
public final class TyrannyViewPacket {

    private final int entityId;
    private final int perspective;

    public TyrannyViewPacket(int entityId, int perspective) {
        this.entityId = entityId;
        this.perspective = perspective;
    }

    public int entityId() {
        return entityId;
    }

    public int perspective() {
        return perspective;
    }

    public static void encode(TyrannyViewPacket packet, FriendlyByteBuf buf) {
        buf.writeInt(packet.entityId);
        buf.writeVarInt(packet.perspective);
    }

    public static TyrannyViewPacket decode(FriendlyByteBuf buf) {
        return new TyrannyViewPacket(buf.readInt(), buf.readVarInt());
    }

    public static void handle(TyrannyViewPacket packet, Supplier<NetworkEvent.Context> supplier) {
        NetworkEvent.Context context = supplier.get();
        // DistExecutor 保证专用服务器不会加载客户端相机类
        context.enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                () -> () -> TyrannyClientEvents.handleView(packet.entityId, packet.perspective)));
        context.setPacketHandled(true);
    }
}
