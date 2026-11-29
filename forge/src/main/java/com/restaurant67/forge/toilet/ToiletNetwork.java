package com.restaurant67.forge.toilet;

import com.restaurant67.common.R67Constants;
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
 * toilet 模块自有网络通道（不改 R67Network）。
 * 服务端在展开/溃散/围观数变化后向该维度玩家广播快照；客户端仅接收缓存，
 * 后续用于结界覆层与围观计数 HUD（TODO 渲染美化）。
 */
public final class ToiletNetwork {

    private static final String PROTOCOL_VERSION = "1";

    private static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(
            new ResourceLocation(R67Constants.MOD_ID, "toilet_sync"),
            () -> PROTOCOL_VERSION,
            PROTOCOL_VERSION::equals,
            PROTOCOL_VERSION::equals);

    private static boolean registered;

    private ToiletNetwork() {
    }

    /** 在模组构造阶段注册数据包（客户端与服务端都会执行）。 */
    public static void register() {
        if (registered) {
            return;
        }
        registered = true;
        CHANNEL.registerMessage(0, ToiletDomainSyncPacket.class,
                ToiletDomainSyncPacket::encode,
                ToiletDomainSyncPacket::decode,
                ToiletDomainSyncPacket::handle,
                Optional.of(NetworkDirection.PLAY_TO_CLIENT));
    }

    /** 向该维度所有玩家广播公厕领域快照。 */
    public static void syncDimension(ServerLevel level) {
        ToiletDomainSyncPacket packet = collect(level.getServer());
        for (ServerPlayer player : level.players()) {
            CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), packet);
        }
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
