package com.restaurant67.neoforge.network;

import com.restaurant67.common.R67Constants;
import com.restaurant67.neoforge.client.ClientSimpleDomainCache;
import io.netty.handler.codec.DecoderException;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.ArrayList;
import java.util.List;

/**
 * 服务器 -> 客户端：全部活跃简易领域快照（#4）。
 *
 * <p>客户端收到后整体替换 {@link ClientSimpleDomainCache}，并据此每 tick 绘制
 * 脚底白色粒子圆环（半径随 integrity 同步变化）。
 */
public final class SimpleDomainSyncPacket implements CustomPacketPayload {

    /** 防恶意包导致内存暴涨的条目上限。 */
    private static final int MAX_DOMAINS = 256;

    /** NeoForge 1.21.1 网络负载类型标识。 */
    public static final CustomPacketPayload.Type<SimpleDomainSyncPacket> TYPE =
            new CustomPacketPayload.Type<>(
                    ResourceLocation.fromNamespaceAndPath(R67Constants.MOD_ID, "simple_domain_sync"));

    /** 播放阶段编解码器。 */
    public static final StreamCodec<RegistryFriendlyByteBuf, SimpleDomainSyncPacket> STREAM_CODEC =
            StreamCodec.of(SimpleDomainSyncPacket::encode, SimpleDomainSyncPacket::decode);

    private final List<Ring> rings;

    public SimpleDomainSyncPacket(List<Ring> rings) {
        this.rings = List.copyOf(rings);
    }

    public List<Ring> rings() {
        return rings;
    }

    @Override
    public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void encode(RegistryFriendlyByteBuf buf, SimpleDomainSyncPacket packet) {
        buf.writeVarInt(packet.rings.size());
        for (Ring ring : packet.rings) {
            buf.writeUtf(ring.dimension());
            buf.writeDouble(ring.cx());
            buf.writeDouble(ring.cy());
            buf.writeDouble(ring.cz());
            buf.writeDouble(ring.radius());
        }
    }

    public static SimpleDomainSyncPacket decode(RegistryFriendlyByteBuf buf) {
        int size = buf.readVarInt();
        if (size < 0 || size > MAX_DOMAINS) {
            throw new DecoderException("非法的简易领域同步条目数量: " + size);
        }
        List<Ring> rings = new ArrayList<>(size);
        for (int i = 0; i < size; i++) {
            rings.add(new Ring(
                    buf.readUtf(),
                    buf.readDouble(),
                    buf.readDouble(),
                    buf.readDouble(),
                    buf.readDouble()));
        }
        return new SimpleDomainSyncPacket(rings);
    }

    /**
     * 客户端处理：仅在客户端分发时触碰客户端缓存类，专用服务器不会加载。
     * Registrar 默认已把处理调度到主线程，此处 enqueueWork 会立即执行。
     */
    public static void handle(SimpleDomainSyncPacket packet, IPayloadContext context) {
        if (FMLEnvironment.dist.isClient()) {
            context.enqueueWork(() -> ClientSimpleDomainCache.accept(packet.rings));
        }
    }

    /** 单个简易领域的同步快照：圆心、维度与当前有效半径。 */
    public record Ring(String dimension, double cx, double cy, double cz, double radius) {
    }
}
