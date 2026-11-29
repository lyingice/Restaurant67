package com.restaurant67.forge.sorcery.network;

import com.restaurant67.forge.sorcery.SorceryPlayerData;
import com.restaurant67.forge.sorcery.client.SorceryClientHooks;
import io.netty.handler.codec.DecoderException;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

/**
 * 服务器 -> 客户端：GUI 上下文（站台情境/传送门冷却/坐标备选）。
 * 客户端收到后打开或原地刷新 SorceryScreen。
 */
public final class SorceryContextPacket {

    /** 防恶意包导致内存暴涨的条目上限。 */
    private static final int MAX_POS = 8;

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

    public static void encode(SorceryContextPacket packet, FriendlyByteBuf buf) {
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

    public static SorceryContextPacket decode(FriendlyByteBuf buf) {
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

    public static void handle(SorceryContextPacket packet, Supplier<NetworkEvent.Context> supplier) {
        NetworkEvent.Context context = supplier.get();
        // DistExecutor 保证专用服务器不会加载客户端 Screen 类
        context.enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                () -> () -> SorceryClientHooks.openOrRefresh(packet)));
        context.setPacketHandled(true);
    }
}
