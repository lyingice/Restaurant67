package com.restaurant67.neoforge.network;

import com.restaurant67.common.R67Constants;
import com.restaurant67.neoforge.SitLearning;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/**
 * 客户端 -> 服务器：类型级坐姿学习。
 *
 * <p>客户端首次对某实体类型完成渲染模型判定后上报；服务端据此覆盖
 * sitting_pose 标签与包围盒启发式。包体只有类型与结论，服务端按类型集合存储。
 */
public final class SitLearnPacket implements CustomPacketPayload {

    /** NeoForge 1.21.1 网络负载类型标识。 */
    public static final CustomPacketPayload.Type<SitLearnPacket> TYPE = new CustomPacketPayload.Type<>(
            ResourceLocation.fromNamespaceAndPath(R67Constants.MOD_ID, "sit_learn"));

    /** 播放阶段编解码器：类型 id + 是否坐姿。 */
    public static final StreamCodec<RegistryFriendlyByteBuf, SitLearnPacket> STREAM_CODEC =
            StreamCodec.of(SitLearnPacket::encode, SitLearnPacket::decode);

    private final ResourceLocation type;
    private final boolean sit;

    public SitLearnPacket(ResourceLocation type, boolean sit) {
        this.type = type;
        this.sit = sit;
    }

    /** 被学习的实体类型 id（与负载类型 type() 区分命名）。 */
    public ResourceLocation entityType() {
        return type;
    }

    public boolean sit() {
        return sit;
    }

    @Override
    public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void encode(RegistryFriendlyByteBuf buf, SitLearnPacket packet) {
        buf.writeResourceLocation(packet.type);
        buf.writeBoolean(packet.sit);
    }

    public static SitLearnPacket decode(RegistryFriendlyByteBuf buf) {
        return new SitLearnPacket(buf.readResourceLocation(), buf.readBoolean());
    }

    /** 服务端处理：只接受客户端 -> 服务端方向，主线程更新学习集合。 */
    public static void handle(SitLearnPacket packet, IPayloadContext context) {
        if (context.flow() == PacketFlow.SERVERBOUND) {
            context.enqueueWork(() -> SitLearning.learn(packet.type, packet.sit));
        }
    }
}
