package com.restaurant67.neoforge.tyrancy.network;

import com.restaurant67.common.R67Constants;
import com.restaurant67.neoforge.tyrancy.client.TyrannyClientEvents;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/**
 * 服务器 -> 客户端：视角附身相机绑定。
 * entityId=宿主实体 id（-1 表示还原相机为自己）；perspective 0=第一人称 1=第三人称背面。
 */
public final class TyrannyViewPacket implements CustomPacketPayload {

    /** NeoForge 1.21.1 网络负载类型标识。 */
    public static final CustomPacketPayload.Type<TyrannyViewPacket> TYPE =
            new CustomPacketPayload.Type<>(
                    ResourceLocation.fromNamespaceAndPath(R67Constants.MOD_ID, "tyranny_view"));

    /** 播放阶段编解码器。 */
    public static final StreamCodec<RegistryFriendlyByteBuf, TyrannyViewPacket> STREAM_CODEC =
            StreamCodec.of(TyrannyViewPacket::encode, TyrannyViewPacket::decode);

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

    @Override
    public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void encode(RegistryFriendlyByteBuf buf, TyrannyViewPacket packet) {
        buf.writeInt(packet.entityId);
        buf.writeVarInt(packet.perspective);
    }

    public static TyrannyViewPacket decode(RegistryFriendlyByteBuf buf) {
        return new TyrannyViewPacket(buf.readInt(), buf.readVarInt());
    }

    /**
     * 客户端处理：仅在客户端分发时触碰客户端相机类，专用服务器不会加载。
     * Registrar 默认已把处理调度到主线程，此处 enqueueWork 会立即执行。
     */
    public static void handle(TyrannyViewPacket packet, IPayloadContext context) {
        if (FMLEnvironment.dist.isClient()) {
            context.enqueueWork(() -> TyrannyClientEvents.handleView(packet.entityId, packet.perspective));
        }
    }
}
