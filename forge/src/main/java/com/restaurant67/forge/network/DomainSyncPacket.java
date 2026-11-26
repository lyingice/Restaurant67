package com.restaurant67.forge.network;

import com.restaurant67.forge.client.ClientDomainCache;
import io.netty.handler.codec.DecoderException;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

/**
 * 服务器 -> 客户端：全部活跃领域快照。
 *
 * <p>每个条目只携带渲染与封禁判断所需的最小字段；客户端收到后整体替换
 * {@link ClientDomainCache}，再按当前维度重建结界覆层缓存。
 */
public final class DomainSyncPacket {

    /** 防恶意包导致内存暴涨的条目上限。 */
    private static final int MAX_DOMAINS = 512;

    private final List<DomainEntry> domains;

    public DomainSyncPacket(List<DomainEntry> domains) {
        this.domains = List.copyOf(domains);
    }

    public List<DomainEntry> domains() {
        return domains;
    }

    public static void encode(DomainSyncPacket packet, FriendlyByteBuf buf) {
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

    public static DomainSyncPacket decode(FriendlyByteBuf buf) {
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

    public static void handle(DomainSyncPacket packet, Supplier<NetworkEvent.Context> supplier) {
        NetworkEvent.Context context = supplier.get();
        // DistExecutor 保证专用服务器不会加载客户端缓存类
        context.enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                () -> () -> ClientDomainCache.accept(packet.domains)));
        context.setPacketHandled(true);
    }

    /** 单个活跃领域的同步快照。 */
    public record DomainEntry(String dimension, double cx, double cy, double cz,
                              int radius, boolean open, long endTick) {
    }
}
