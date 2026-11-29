package com.restaurant67.neoforge.toilet;

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

import java.util.ArrayList;
import java.util.List;

/**
 * toilet 模块自有网络通道（NeoForge CustomPacketPayload 实现，不改 R67Network）。
 * 服务端在展开/溃散/围观数变化后向该维度玩家广播快照；客户端仅接收缓存，
 * 后续用于结界覆层与围观计数 HUD（TODO 渲染美化）。
 */
public final class ToiletNetwork {

    /** 网络协议版本：两端不一致时 NeoForge 会拒绝连接。 */
    private static final String PROTOCOL_VERSION = "1";

    private ToiletNetwork() {
    }

    /** 在模组构造阶段注册网络负载（客户端与服务端都会执行）。 */
    public static void register(RegisterPayloadHandlersEvent event) {
        event.registrar(PROTOCOL_VERSION)
                .playToClient(ToiletDomainSyncPacket.TYPE, ToiletDomainSyncPacket.STREAM_CODEC,
                        ToiletDomainSyncPacket::handle);
    }

    /** 向该维度所有玩家广播公厕领域快照。 */
    public static void syncDimension(ServerLevel level) {
        PacketDistributor.sendToPlayersInDimension(level, collect(level.getServer()));
    }

    /** 汇总所有维度的活跃公厕领域。 */
    private static ToiletDomainSyncPacket collect(MinecraftServer server) {
        List<ToiletDomainSyncPacket.Entry> entries = new ArrayList<>();
        for (ServerLevel level : server.getAllLevels()) {
            for (ToiletDomainManager.ToiletDomainState state : ToiletDomainManager.get(level).activeDomains()) {
                entries.add(new ToiletDomainSyncPacket.Entry(
                        state.dimension, state.cx, state.cy, state.cz,
                        state.radius, state.open, state.spectatorCount, state.endTick));
            }
        }
        return new ToiletDomainSyncPacket(entries);
    }
}
