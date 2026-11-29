package com.restaurant67.forge.network;

import com.restaurant67.forge.client.ClientModuleBarrierCache;
import io.netty.handler.codec.DecoderException;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

/**
 * 服务器 -> 客户端：全部活跃模块封闭球快照（tyrancy/sorcery/station/toilet）。
 *
 * <p>模块球由 {@code SealedRegions} 聚合，本包定期（每 20 tick）或球集合变化时下发。
 * 客户端收到后整体替换 {@link ClientModuleBarrierCache}，并据此在球内实心方块外层
 * 绘制结界覆层；球消失/过期后覆层随之清除。
 */
public final class ModuleBarrierSyncPacket {

    /** 防恶意包导致内存暴涨的条目上限。 */
    private static final int MAX_ENTRIES = 512;

    private final List<Entry> entries;

    public ModuleBarrierSyncPacket(List<Entry> entries) {
        this.entries = List.copyOf(entries);
    }

    public List<Entry> entries() {
        return entries;
    }

    public static void encode(ModuleBarrierSyncPacket packet, FriendlyByteBuf buf) {
        buf.writeVarInt(packet.entries.size());
        for (Entry entry : packet.entries) {
            buf.writeUtf(entry.dimension());
            buf.writeDouble(entry.cx());
            buf.writeDouble(entry.cy());
            buf.writeDouble(entry.cz());
            buf.writeDouble(entry.radius());
            buf.writeLong(entry.endTick());
        }
    }

    public static ModuleBarrierSyncPacket decode(FriendlyByteBuf buf) {
        int size = buf.readVarInt();
        if (size < 0 || size > MAX_ENTRIES) {
            throw new DecoderException("非法的模块结界同步条目数量: " + size);
        }
        List<Entry> entries = new ArrayList<>(size);
        for (int i = 0; i < size; i++) {
            entries.add(new Entry(
                    buf.readUtf(),
                    buf.readDouble(),
                    buf.readDouble(),
                    buf.readDouble(),
                    buf.readDouble(),
                    buf.readLong()));
        }
        return new ModuleBarrierSyncPacket(entries);
    }

    public static void handle(ModuleBarrierSyncPacket packet, Supplier<NetworkEvent.Context> supplier) {
        NetworkEvent.Context context = supplier.get();
        // DistExecutor 保证专用服务器不会加载客户端缓存类
        context.enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                () -> () -> ClientModuleBarrierCache.accept(packet.entries)));
        context.setPacketHandled(true);
    }

    /**
     * 单个模块封闭球的同步快照。
     *
     * @param endTick 预计溃散 gameTime；0 表示不按时间自动失效
     */
    public record Entry(String dimension, double cx, double cy, double cz,
                        double radius, long endTick) {
    }
}
