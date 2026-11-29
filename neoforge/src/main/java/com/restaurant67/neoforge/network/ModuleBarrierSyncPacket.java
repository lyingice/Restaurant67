package com.restaurant67.neoforge.network;

import com.restaurant67.common.R67Constants;
import com.restaurant67.neoforge.client.ClientModuleBarrierCache;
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
 * 服务器 -> 客户端：全部活跃模块封闭球快照（tyrancy/sorcery/station/toilet）。
 *
 * <p>模块球由 {@code SealedRegions} 聚合，本包定期（每 20 tick）或球集合变化时下发。
 * 客户端收到后整体替换 {@link ClientModuleBarrierCache}，并据此在球内实心方块外层
 * 绘制结界覆层；球消失/过期后覆层随之清除。
 */
public final class ModuleBarrierSyncPacket implements CustomPacketPayload {

    /** 防恶意包导致内存暴涨的条目上限。 */
    private static final int MAX_ENTRIES = 512;

    /** NeoForge 1.21.1 网络负载类型标识。 */
    public static final CustomPacketPayload.Type<ModuleBarrierSyncPacket> TYPE =
            new CustomPacketPayload.Type<>(
                    ResourceLocation.fromNamespaceAndPath(R67Constants.MOD_ID, "module_barrier_sync"));

    /** 播放阶段编解码器。 */
    public static final StreamCodec<RegistryFriendlyByteBuf, ModuleBarrierSyncPacket> STREAM_CODEC =
            StreamCodec.of(ModuleBarrierSyncPacket::encode, ModuleBarrierSyncPacket::decode);

    private final List<Entry> entries;

    public ModuleBarrierSyncPacket(List<Entry> entries) {
        this.entries = List.copyOf(entries);
    }

    public List<Entry> entries() {
        return entries;
    }

    @Override
    public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void encode(RegistryFriendlyByteBuf buf, ModuleBarrierSyncPacket packet) {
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

    public static ModuleBarrierSyncPacket decode(RegistryFriendlyByteBuf buf) {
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

    /**
     * 客户端处理：仅在客户端分发时触碰客户端缓存类，专用服务器不会加载。
     * Registrar 默认已把处理调度到主线程，此处 enqueueWork 会立即执行。
     */
    public static void handle(ModuleBarrierSyncPacket packet, IPayloadContext context) {
        if (FMLEnvironment.dist.isClient()) {
            context.enqueueWork(() -> ClientModuleBarrierCache.accept(packet.entries));
        }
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
