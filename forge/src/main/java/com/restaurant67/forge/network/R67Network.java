package com.restaurant67.forge.network;

import com.restaurant67.common.DomainState;
import com.restaurant67.common.R67Constants;
import com.restaurant67.forge.DomainManager;
import com.restaurant67.forge.SealedRegions;
import com.restaurant67.forge.SimpleDomainManager;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * 领域同步网络通道。
 *
 * <p>服务端在 deploy/collapse 后向该维度玩家广播全量快照，玩家登录/换维度/重生时
 * 也发送全量；客户端仅接收，用于结界覆层渲染。
 */
public final class R67Network {

    /** 协议版本：v5 新增快速收起领域的客户端请求。 */
    private static final String PROTOCOL_VERSION = "5";

    private static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(
            new ResourceLocation(R67Constants.MOD_ID, "domain_sync"),
            () -> PROTOCOL_VERSION,
            PROTOCOL_VERSION::equals,
            PROTOCOL_VERSION::equals);

    private static boolean registered;

    private R67Network() {
    }

    /** 在模组构造阶段注册数据包（客户端与服务端都会执行）。 */
    public static void register() {
        if (registered) {
            return;
        }
        registered = true;
        CHANNEL.registerMessage(0, DomainSyncPacket.class,
                DomainSyncPacket::encode,
                DomainSyncPacket::decode,
                DomainSyncPacket::handle,
                Optional.of(NetworkDirection.PLAY_TO_CLIENT));
        // 客户端 -> 服务器：实体类型级坐姿学习
        CHANNEL.registerMessage(1, SitLearnPacket.class,
                SitLearnPacket::encode,
                SitLearnPacket::decode,
                SitLearnPacket::handle,
                Optional.of(NetworkDirection.PLAY_TO_SERVER));
        // 服务器 -> 客户端：简易领域圆心/半径同步（#4 粒子圆环）
        CHANNEL.registerMessage(2, SimpleDomainSyncPacket.class,
                SimpleDomainSyncPacket::encode,
                SimpleDomainSyncPacket::decode,
                SimpleDomainSyncPacket::handle,
                Optional.of(NetworkDirection.PLAY_TO_CLIENT));
        // 服务器 -> 客户端：模块封闭球同步（tyrancy/sorcery/station/toilet 内部结界覆层）
        CHANNEL.registerMessage(3, ModuleBarrierSyncPacket.class,
                ModuleBarrierSyncPacket::encode,
                ModuleBarrierSyncPacket::decode,
                ModuleBarrierSyncPacket::handle,
                Optional.of(NetworkDirection.PLAY_TO_CLIENT));
        // 客户端 -> 服务器：右 Alt 快捷收起领域
        CHANNEL.registerMessage(4, FastClosePacket.class,
                FastClosePacket::encode,
                FastClosePacket::decode,
                FastClosePacket::handle,
                Optional.of(NetworkDirection.PLAY_TO_SERVER));
    }

    /** 客户端请求服务端快速收起自己的领域。 */
    public static void sendFastClose() {
        CHANNEL.sendToServer(new FastClosePacket());
    }

    /** 客户端向服务器发送坐姿类型学习结果。 */
    public static void sendToServer(SitLearnPacket packet) {
        CHANNEL.sendToServer(packet);
    }

    /** 向单个玩家发送全量领域快照（登录/换维度/重生）。 */
    public static void syncFullTo(ServerPlayer player) {
        MinecraftServer server = player.getServer();
        if (server == null) {
            return;
        }
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), collect(server));
        // 简易领域随登录/换维度/重生一并下发，客户端据此重建粒子圆环
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), collectSimple(server));
        // 模块球随登录/换维度/重生一并下发，客户端据此重建内部结界覆层
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), collectModuleBarriers(server));
    }

    /** 向该维度的所有玩家广播全量快照（deploy/collapse 后调用）。 */
    public static void syncDimension(ServerLevel level) {
        MinecraftServer server = level.getServer();
        DomainSyncPacket packet = collect(server);
        for (ServerPlayer player : level.players()) {
            CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), packet);
        }
    }

    /** 向该维度的所有玩家广播简易领域快照（激活/衰减/失效时调用）。 */
    public static void syncSimpleDimension(ServerLevel level) {
        MinecraftServer server = level.getServer();
        SimpleDomainSyncPacket packet = collectSimple(server);
        for (ServerPlayer player : level.players()) {
            CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), packet);
        }
    }

    /** 向该维度的所有玩家广播模块封闭球快照（每 20 tick 或球集合变化时调用）。 */
    public static void syncModuleBarriersDimension(ServerLevel level) {
        MinecraftServer server = level.getServer();
        ModuleBarrierSyncPacket packet = collectModuleBarriers(server);
        for (ServerPlayer player : level.players()) {
            CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), packet);
        }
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

    /** 汇总所有维度的活跃模块封闭球（SealedRegions 聚合的 tyrancy/sorcery/station/toilet）。 */
    private static ModuleBarrierSyncPacket collectModuleBarriers(MinecraftServer server) {
        List<ModuleBarrierSyncPacket.Entry> entries = new ArrayList<>();
        for (ServerLevel level : server.getAllLevels()) {
            String dimension = level.dimension().location().toString();
            for (SealedRegions.SphereView view : SealedRegions.snapshot(level)) {
                entries.add(new ModuleBarrierSyncPacket.Entry(
                        dimension, view.cx(), view.cy(), view.cz(), view.radius(), view.endTick()));
            }
        }
        return new ModuleBarrierSyncPacket(entries);
    }
}
