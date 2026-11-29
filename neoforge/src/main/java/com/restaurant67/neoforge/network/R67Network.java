package com.restaurant67.neoforge.network;

import com.restaurant67.common.DomainState;
import com.restaurant67.neoforge.DomainManager;
import com.restaurant67.neoforge.SimpleDomainManager;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

import java.util.ArrayList;
import java.util.List;

/**
 * 领域同步网络通道（NeoForge CustomPacketPayload 实现）。
 *
 * <p>服务端在 deploy/collapse 后向该维度玩家广播全量快照，玩家登录/换维度/重生时
 * 也发送全量；客户端仅接收，用于结界覆层渲染。
 */
public final class R67Network {

    /** 网络协议版本：v3 新增简易领域同步包（与 Forge 一致）；两端不一致时 NeoForge 会拒绝连接。 */
    private static final String PROTOCOL_VERSION = "3";

    private R67Network() {
    }

    /** 在模组构造阶段注册数据包（客户端与服务端都会执行）。 */
    public static void register(RegisterPayloadHandlersEvent event) {
        event.registrar(PROTOCOL_VERSION)
                .playToClient(DomainSyncPacket.TYPE, DomainSyncPacket.STREAM_CODEC, DomainSyncPacket::handle)
                // 服务器 -> 客户端：简易领域圆心/半径同步（#4 粒子圆环）
                .playToClient(SimpleDomainSyncPacket.TYPE, SimpleDomainSyncPacket.STREAM_CODEC,
                        SimpleDomainSyncPacket::handle)
                // 客户端 -> 服务器：实体类型级坐姿学习
                .playToServer(SitLearnPacket.TYPE, SitLearnPacket.STREAM_CODEC, SitLearnPacket::handle);
    }

    /** 客户端向服务器发送坐姿类型学习结果。 */
    public static void sendToServer(SitLearnPacket packet) {
        PacketDistributor.sendToServer(packet);
    }

    /** 向单个玩家发送全量领域快照（登录/换维度/重生）。 */
    public static void syncFullTo(ServerPlayer player) {
        MinecraftServer server = player.getServer();
        if (server == null) {
            return;
        }
        PacketDistributor.sendToPlayer(player, collect(server));
        // 简易领域随登录/换维度/重生一并下发，客户端据此重建粒子圆环
        PacketDistributor.sendToPlayer(player, collectSimple(server));
    }

    /** 向该维度的所有玩家广播全量快照（deploy/collapse 后调用）。 */
    public static void syncDimension(ServerLevel level) {
        PacketDistributor.sendToPlayersInDimension(level, collect(level.getServer()));
    }

    /** 向该维度的所有玩家广播简易领域快照（激活/衰减/失效时调用）。 */
    public static void syncSimpleDimension(ServerLevel level) {
        PacketDistributor.sendToPlayersInDimension(level, collectSimple(level.getServer()));
    }

    /** 汇总所有维度的活跃领域；领域数量很小，直接构造列表即可。 */
    private static DomainSyncPacket collect(MinecraftServer server) {
        List<DomainSyncPacket.DomainEntry> entries = new ArrayList<>();
        for (ServerLevel level : server.getAllLevels()) {
            for (DomainState state : DomainManager.get(level).activeDomains()) {
                entries.add(new DomainSyncPacket.DomainEntry(
                        state.dimension, state.cx, state.cy, state.cz,
                        state.radius, state.open, state.endTick));
            }
        }
        return new DomainSyncPacket(entries);
    }

    /** 汇总所有维度的活跃简易领域；半径取当前 integrity 换算值。 */
    private static SimpleDomainSyncPacket collectSimple(MinecraftServer server) {
        List<SimpleDomainSyncPacket.Ring> rings = new ArrayList<>();
        for (ServerLevel level : server.getAllLevels()) {
            for (SimpleDomainManager.SimpleDomainState state
                    : SimpleDomainManager.get(level).activeDomains()) {
                rings.add(new SimpleDomainSyncPacket.Ring(
                        state.dimension, state.cx, state.cy, state.cz, state.radius()));
            }
        }
        return new SimpleDomainSyncPacket(rings);
    }
}
