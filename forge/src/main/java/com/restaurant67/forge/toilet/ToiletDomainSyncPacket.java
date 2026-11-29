package com.restaurant67.forge.toilet;

import com.restaurant67.forge.toilet.client.ClientToiletCache;
import io.netty.handler.codec.DecoderException;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

/**
 * 服务器 -> 客户端：全部活跃公厕领域快照。
 * 客户端收到后整体替换 {@link ClientToiletCache}（渲染美化 TODO）。
 */
public final class ToiletDomainSyncPacket {

    /** 防恶意包导致内存暴涨的条目上限。 */
    private static final int MAX_DOMAINS = 256;

    private final List<Entry> entries;

    public ToiletDomainSyncPacket(List<Entry> entries) {
        this.entries = List.copyOf(entries);
    }

    public List<Entry> entries() {
        return entries;
    }

    public static void encode(ToiletDomainSyncPacket packet, FriendlyByteBuf buf) {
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

    public static ToiletDomainSyncPacket decode(FriendlyByteBuf buf) {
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

    public static void handle(ToiletDomainSyncPacket packet, Supplier<NetworkEvent.Context> supplier) {
        NetworkEvent.Context context = supplier.get();
        // DistExecutor 保证专用服务器不会加载客户端缓存类
        context.enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                () -> () -> ClientToiletCache.accept(packet.entries)));
        context.setPacketHandled(true);
    }

    /** 单个公厕领域快照：圆心、维度、半径、开闭、围观计数与结束时刻。 */
    public record Entry(String dimension, double cx, double cy, double cz,
                        int radius, boolean open, int spectators, long endTick) {
    }
}
