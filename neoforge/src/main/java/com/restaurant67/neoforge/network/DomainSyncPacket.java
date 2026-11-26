package com.restaurant67.neoforge.network;

import com.restaurant67.common.R67Constants;
import com.restaurant67.neoforge.client.ClientDomainCache;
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
 * 服务器 -> 客户端：全部活跃领域快照。
 *
 * <p>每个条目只携带渲染与封禁判断所需的最小字段；客户端收到后整体替换
 * {@link ClientDomainCache}，再按当前维度重建结界覆层缓存。
 */
public final class DomainSyncPacket implements CustomPacketPayload {

    /** 防恶意包导致内存暴涨的条目上限。 */
    private static final int MAX_DOMAINS = 512;

    /** NeoForge 1.21.1 网络负载类型标识。 */
    public static final CustomPacketPayload.Type<DomainSyncPacket> TYPE = new CustomPacketPayload.Type<>(
            ResourceLocation.fromNamespaceAndPath(R67Constants.MOD_ID, "domain_sync"));

    /** 客户端绑定的播放阶段编解码器。 */
    public static final StreamCodec<RegistryFriendlyByteBuf, DomainSyncPacket> STREAM_CODEC =
            StreamCodec.of(DomainSyncPacket::encode, DomainSyncPacket::decode);

    private final List<DomainEntry> domains;

    public DomainSyncPacket(List<DomainEntry> domains) {
        this.domains = List.copyOf(domains);
    }

    public List<DomainEntry> domains() {
        return domains;
    }

    @Override
    public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void encode(RegistryFriendlyByteBuf buf, DomainSyncPacket packet) {
        buf.writeVarInt(packet.domains.size());
        for (DomainEntry entry : packet.domains) {
            buf.writeUtf(entry.dimension());
            buf.writeDouble(entry.cx());
            buf.writeDouble(entry.cy());
            buf.writeDouble(entry.cz());
            buf.writeInt(entry.radius());
            buf.writeBoolean(entry.open());
            buf.writeLong(entry.endTick());
        }
    }

    public static DomainSyncPacket decode(RegistryFriendlyByteBuf buf) {
        int size = buf.readVarInt();
        if (size < 0 || size > MAX_DOMAINS) {
            throw new DecoderException("非法的领域同步条目数量: " + size);
        }
        List<DomainEntry> entries = new ArrayList<>(size);
        for (int i = 0; i < size; i++) {
            entries.add(new DomainEntry(
                    buf.readUtf(),
                    buf.readDouble(),
                    buf.readDouble(),
                    buf.readDouble(),
                    buf.readInt(),
                    buf.readBoolean(),
                    buf.readLong()));
        }
        return new DomainSyncPacket(entries);
    }

    /**
     * 客户端处理：仅在客户端分发时触碰客户端缓存类，专用服务器不会加载。
     * Registrar 默认已把处理调度到主线程，此处 enqueueWork 会立即执行。
     */
    public static void handle(DomainSyncPacket packet, IPayloadContext context) {
        if (FMLEnvironment.dist.isClient()) {
            context.enqueueWork(() -> ClientDomainCache.accept(packet.domains));
        }
    }

    /** 单个活跃领域的同步快照。 */
    public record DomainEntry(String dimension, double cx, double cy, double cz,
                              int radius, boolean open, long endTick) {
    }
}
