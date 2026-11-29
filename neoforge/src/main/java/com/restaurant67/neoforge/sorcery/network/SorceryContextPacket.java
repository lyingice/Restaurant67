package com.restaurant67.neoforge.sorcery.network;

import com.restaurant67.common.R67Constants;
import com.restaurant67.neoforge.sorcery.SorceryPlayerData;
import com.restaurant67.neoforge.sorcery.client.SorceryClientHooks;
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
 * 服务器 -> 客户端：GUI 上下文（站台情境/传送门冷却/坐标备选）。
 * 客户端收到后打开或原地刷新 SorceryScreen。
 */
public final class SorceryContextPacket implements CustomPacketPayload {

    /** 防恶意包导致内存暴涨的条目上限。 */
    private static final int MAX_POS = 8;

    /** NeoForge 1.21.1 网络负载类型标识。 */
    public static final CustomPacketPayload.Type<SorceryContextPacket> TYPE =
            new CustomPacketPayload.Type<>(
                    ResourceLocation.fromNamespaceAndPath(R67Constants.MOD_ID, "sorcery_context"));

    /** 播放阶段编解码器。 */
    public static final StreamCodec<RegistryFriendlyByteBuf, SorceryContextPacket> STREAM_CODEC =
            StreamCodec.of(SorceryContextPacket::encode, SorceryContextPacket::decode);

    private final boolean inStation;
    private final int cooldownSeconds;
    private final List<SorceryPlayerData.SavedPos> positions;

    public SorceryContextPacket(boolean inStation, int cooldownSeconds,
                                List<SorceryPlayerData.SavedPos> positions) {
        this.inStation = inStation;
        this.cooldownSeconds = cooldownSeconds;
        this.positions = List.copyOf(positions);
    }

    public boolean inStation() {
        return inStation;
    }

    public int cooldownSeconds() {
        return cooldownSeconds;
    }

    public List<SorceryPlayerData.SavedPos> positions() {
        return positions;
    }

    @Override
    public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void encode(RegistryFriendlyByteBuf buf, SorceryContextPacket packet) {
        buf.writeBoolean(packet.inStation);
        buf.writeVarInt(packet.cooldownSeconds);
        buf.writeVarInt(packet.positions.size());
        for (SorceryPlayerData.SavedPos pos : packet.positions) {
            buf.writeUtf(pos.name(), 32);
            buf.writeUtf(pos.dimension(), 64);
            buf.writeDouble(pos.x());
            buf.writeDouble(pos.y());
            buf.writeDouble(pos.z());
        }
    }

    public static SorceryContextPacket decode(RegistryFriendlyByteBuf buf) {
        boolean inStation = buf.readBoolean();
        int cooldownSeconds = buf.readVarInt();
        int size = buf.readVarInt();
        if (size < 0 || size > MAX_POS) {
            throw new DecoderException("非法的坐标备选数量: " + size);
        }
        List<SorceryPlayerData.SavedPos> positions = new ArrayList<>(size);
        for (int i = 0; i < size; i++) {
            positions.add(new SorceryPlayerData.SavedPos(
                    buf.readUtf(32), buf.readUtf(64),
                    buf.readDouble(), buf.readDouble(), buf.readDouble()));
        }
        return new SorceryContextPacket(inStation, cooldownSeconds, positions);
    }

    /**
     * 客户端处理：仅在客户端分发时触碰客户端 Screen 类，专用服务器不会加载。
     * Registrar 默认已把处理调度到主线程，此处 enqueueWork 会立即执行。
     */
    public static void handle(SorceryContextPacket packet, IPayloadContext context) {
        if (FMLEnvironment.dist.isClient()) {
            context.enqueueWork(() -> SorceryClientHooks.openOrRefresh(packet));
        }
    }
}
