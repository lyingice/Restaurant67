package com.restaurant67.neoforge.toilet;

import com.restaurant67.common.R67Constants;
import com.restaurant67.neoforge.toilet.client.ClientToiletCache;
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
 * 服务器 -> 客户端：全部活跃公厕领域快照。
 * 客户端收到后整体替换 {@link ClientToiletCache}（渲染美化 TODO）。
 */
public final class ToiletDomainSyncPacket implements CustomPacketPayload {

    /** 防恶意包导致内存暴涨的条目上限。 */
    private static final int MAX_DOMAINS = 256;

    /** NeoForge 1.21.1 网络负载类型标识。 */
    public static final CustomPacketPayload.Type<ToiletDomainSyncPacket> TYPE =
            new CustomPacketPayload.Type<>(
                    ResourceLocation.fromNamespaceAndPath(R67Constants.MOD_ID, "toilet_sync"));

    /** 播放阶段编解码器。 */
    public static final StreamCodec<RegistryFriendlyByteBuf, ToiletDomainSyncPacket> STREAM_CODEC =
            StreamCodec.of(ToiletDomainSyncPacket::encode, ToiletDomainSyncPacket::decode);

    private final List<Entry> entries;

    public ToiletDomainSyncPacket(List<Entry> entries) {
        this.entries = List.copyOf(entries);
    }

    public List<Entry> entries() {
        return entries;
    }

    @Override
    public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void encode(RegistryFriendlyByteBuf buf, ToiletDomainSyncPacket packet) {
        buf.writeVarInt(packet.entries.size());
        for (Entry entry : packet.entries) {
            buf.writeUtf(entry.dimension());
            buf.writeDouble(entry.cx());
            buf.writeDouble(entry.cy());
            buf.writeDouble(entry.cz());
            buf.writeVarInt(entry.radius());
            buf.writeBoolean(entry.open());
            buf.writeVarInt(entry.spectators());
            buf.writeLong(entry.endTick());
        }
    }

    public static ToiletDomainSyncPacket decode(RegistryFriendlyByteBuf buf) {
        int size = buf.readVarInt();
        if (size < 0 || size > MAX_DOMAINS) {
            throw new DecoderException("非法的公厕领域同步条目数量: " + size);
        }
        List<Entry> entries = new ArrayList<>(size);
        for (int i = 0; i < size; i++) {
            entries.add(new Entry(
                    buf.readUtf(),
                    buf.readDouble(), buf.readDouble(), buf.readDouble(),
                    buf.readVarInt(), buf.readBoolean(), buf.readVarInt(), buf.readLong()));
        }
        return new ToiletDomainSyncPacket(entries);
    }

    /**
     * 客户端处理：仅在客户端分发时触碰客户端缓存类，专用服务器不会加载。
     * Registrar 默认已把处理调度到主线程，此处 enqueueWork 会立即执行。
     */
    public static void handle(ToiletDomainSyncPacket packet, IPayloadContext context) {
        if (FMLEnvironment.dist.isClient()) {
            context.enqueueWork(() -> ClientToiletCache.accept(packet.entries));
        }
    }

    /** 单个公厕领域快照：圆心、维度、半径、开闭、围观计数与结束时刻。 */
    public record Entry(String dimension, double cx, double cy, double cz,
                        int radius, boolean open, int spectators, long endTick) {
    }
}
