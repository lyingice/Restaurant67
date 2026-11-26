package com.restaurant67.forge.network;

import com.restaurant67.forge.SitLearning;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/**
 * 客户端 -> 服务器：类型级坐姿学习。
 *
 * <p>客户端首次对某实体类型完成渲染模型判定后上报；服务端据此覆盖
 * sitting_pose 标签与包围盒启发式。包体只有类型与结论，服务端按类型集合存储。
 */
public final class SitLearnPacket {

    private final ResourceLocation type;
    private final boolean sit;

    public SitLearnPacket(ResourceLocation type, boolean sit) {
        this.type = type;
        this.sit = sit;
    }

    public ResourceLocation type() {
        return type;
    }

    public boolean sit() {
        return sit;
    }

    public static void encode(SitLearnPacket packet, FriendlyByteBuf buf) {
        buf.writeResourceLocation(packet.type);
        buf.writeBoolean(packet.sit);
    }

    public static SitLearnPacket decode(FriendlyByteBuf buf) {
        return new SitLearnPacket(buf.readResourceLocation(), buf.readBoolean());
    }

    public static void handle(SitLearnPacket packet, Supplier<NetworkEvent.Context> supplier) {
        NetworkEvent.Context context = supplier.get();
        // 仅处理服务端收到的 C2S 包；无发送者（客户端误收）直接忽略
        if (context.getDirection() == NetworkDirection.PLAY_TO_SERVER
                && context.getSender() != null) {
            context.enqueueWork(() -> SitLearning.learn(packet.type, packet.sit));
        }
        context.setPacketHandled(true);
    }
}
