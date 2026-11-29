package com.restaurant67.forge.network;

import com.restaurant67.forge.client.ClientSimpleDomainCache;
import io.netty.handler.codec.DecoderException;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

/**
 * 服务器 -> 客户端：全部活跃简易领域快照（#4）。
 *
 * <p>客户端收到后整体替换 {@link ClientSimpleDomainCache}，并据此每 tick 绘制
 * 脚底白色粒子圆环（半径随 integrity 同步变化）。
 */
public final class SimpleDomainSyncPacket {

    /** 防恶意包导致内存暴涨的条目上限。 */
    private static final int MAX_DOMAINS = 256;

    private final List<Ring> rings;

    public SimpleDomainSyncPacket(List<Ring> rings) {
        this.rings = List.copyOf(rings);
    }

    public List<Ring> rings() {
        return rings;
    }

    public static void encode(SimpleDomainSyncPacket packet, FriendlyByteBuf buf) {
        buf.writeVarInt(packet.rings.size());
        for (Ring ring : packet.rings) {
            buf.writeUtf(ring.dimension());
            buf.writeDouble(ring.cx());
            buf.writeDouble(ring.cy());
            buf.writeDouble(ring.cz());
            buf.writeDouble(ring.radius());
        }
    }

    public static SimpleDomainSyncPacket decode(FriendlyByteBuf buf) {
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

    public static void handle(SimpleDomainSyncPacket packet, Supplier<NetworkEvent.Context> supplier) {
        NetworkEvent.Context context = supplier.get();
        // DistExecutor 保证专用服务器不会加载客户端缓存类
        context.enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                () -> () -> ClientSimpleDomainCache.accept(packet.rings)));
        context.setPacketHandled(true);
    }

    /** 单个简易领域的同步快照：圆心、维度与当前有效半径。 */
    public record Ring(String dimension, double cx, double cy, double cz, double radius) {
    }
}
