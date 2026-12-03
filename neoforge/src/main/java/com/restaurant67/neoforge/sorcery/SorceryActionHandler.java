package com.restaurant67.neoforge.sorcery;

import com.restaurant67.neoforge.R67Sounds;
import com.restaurant67.neoforge.sorcery.network.SorceryActionPacket;
import com.restaurant67.neoforge.sorcery.network.SorceryNetwork;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.phys.Vec3;
import com.restaurant67.neoforge.DomainLocks;

/**
 * GUI 选择的服务端执行器：所有动作只信任服务端校验后的数据。
 * 站台专属动作的实际调用留 TODO 占位（lead 接线 StationManager）。
 */
public final class SorceryActionHandler {

    /** 坐标绝对值上限（防恶意包）。 */
    private static final double MAX_COORD = 3.0E7D;

    private SorceryActionHandler() {
    }

    public static void handle(ServerPlayer player, SorceryActionPacket packet) {
        switch (packet.action()) {
            case SorceryActionPacket.OPEN_PORTAL -> openPortal(player, packet);
            case SorceryActionPacket.SAVE_POS -> savePos(player, packet);
            case SorceryActionPacket.DELETE_POS -> deletePos(player, packet);
            case SorceryActionPacket.DIGEST -> SorceryCaster.castDigestSelf(player);
            case SorceryActionPacket.DEPLOY_CLOSED -> deploy(player, false);
            case SorceryActionPacket.DEPLOY_OPEN -> deploy(player, true);
            case SorceryActionPacket.STATION_FLOOR -> stationFloor(player, packet.floor());
            case SorceryActionPacket.STATION_FOOD -> stationFood(player);
            default -> { }
        }
    }

    /**
     * 站台情境判定：GUI 是否显示站台专属选项。
     *
     * <p>TODO(lead 接线)：station 模块就绪后追加「站台领域内」判定，例如：
     * {@code StationManager.get(level).isInsideStation(player)}。
     * 当前仅按 station pocket 维度判定。
     */
    public static boolean isInStationContext(ServerPlayer player) {
        if (player.serverLevel().dimension().location().toString().equals("restaurant67:station")) {
            return true;
        }
        MinecraftServer server = player.getServer();
        return server != null
                && com.restaurant67.neoforge.station.StationManager.get(server).findStateFor(player.getUUID()) != null;
    }

    private static boolean validPos(double x, double y, double z) {
        return Double.isFinite(x) && Double.isFinite(y) && Double.isFinite(z)
                && Math.abs(x) <= MAX_COORD && Math.abs(z) <= MAX_COORD
                && Math.abs(y) <= MAX_COORD;
    }

    private static void openPortal(ServerPlayer player, SorceryActionPacket packet) {
        ServerLevel level = player.serverLevel();
        MinecraftServer server = player.getServer();
        if (server == null) {
            return;
        }
        if (!validPos(packet.x(), packet.y(), packet.z())) {
            player.displayClientMessage(
                    Component.translatable("message.restaurant67.sorcery.invalid_pos"), true);
            return;
        }
        SorceryPlayerData data = SorceryPlayerData.get(server);
        if (!data.portalReady(player)) {
            int seconds = (int) Math.ceil(data.portalRemainingTicks(player) / 20.0D);
            player.displayClientMessage(
                    Component.translatable("message.restaurant67.sorcery.portal_cooldown", seconds), true);
            return;
        }
        ResourceLocation id = ResourceLocation.tryParse(packet.dimension());
        ServerLevel dest = id == null ? null
                : server.getLevel(ResourceKey.create(Registries.DIMENSION, id));
        if (dest == null) {
            player.displayClientMessage(
                    Component.translatable("message.restaurant67.sorcery.dim_missing"), true);
            return;
        }
        SorceryPortalEntity portal = SorceryRegistry.SORCERY_PORTAL.get().create(level);
        if (portal == null) {
            return;
        }
        portal.configure(player.getUUID(), packet.dimension(), packet.x(), packet.y(), packet.z());
        // 门前 2 格生成，玩家走进去即传送
        Vec3 look = player.getLookAngle();
        portal.moveTo(player.getX() + look.x * 2.0D, player.getY(), player.getZ() + look.z * 2.0D,
                player.getYRot(), 0.0F);
        level.addFreshEntity(portal);
        data.markPortalUsed(player);
        player.displayClientMessage(
                Component.translatable("message.restaurant67.sorcery.portal_opened"), true);
        level.playSound(null, player.getX(), player.getY(), player.getZ(),
                R67Sounds.DOMAIN_OPEN.get(), SoundSource.PLAYERS, 0.8F, 1.0F);
    }

    private static void savePos(ServerPlayer player, SorceryActionPacket packet) {
        MinecraftServer server = player.getServer();
        if (server == null) {
            return;
        }
        if (!validPos(packet.x(), packet.y(), packet.z())) {
            player.displayClientMessage(
                    Component.translatable("message.restaurant67.sorcery.invalid_pos"), true);
            return;
        }
        SorceryPlayerData data = SorceryPlayerData.get(server);
        String name = packet.name().trim();
        if (name.isEmpty()) {
            name = "pos" + (data.positions(player).size() + 1);
        }
        boolean ok = data.addPosition(player, new SorceryPlayerData.SavedPos(
                name, packet.dimension(), packet.x(), packet.y(), packet.z()));
        player.displayClientMessage(Component.translatable(ok
                ? "message.restaurant67.sorcery.pos_saved"
                : "message.restaurant67.sorcery.pos_full"), true);
        // 刷新 GUI 坐标备选列表
        SorceryNetwork.sendContextTo(player);
    }

    private static void deletePos(ServerPlayer player, SorceryActionPacket packet) {
        MinecraftServer server = player.getServer();
        if (server == null) {
            return;
        }
        if (SorceryPlayerData.get(server).removePosition(player, packet.name())) {
            player.displayClientMessage(
                    Component.translatable("message.restaurant67.sorcery.pos_deleted"), true);
        }
        SorceryNetwork.sendContextTo(player);
    }

    private static void deploy(ServerPlayer player, boolean open) {
        MinecraftServer server = player.getServer();
        if (server != null && SorceryDomainManager.hasActiveGlobal(server, player.getUUID())) {
            player.displayClientMessage(
                    Component.translatable("message.restaurant67.sorcery.domain_active"), true);
            return;
        }
        if (com.restaurant67.neoforge.station.StationManager.isPlayerInStation(player)) {
            player.displayClientMessage(
                    Component.translatable("message.restaurant67.domain.no_domain_in_station"), true);
            return;
        }
        if (server != null && DomainLocks.hasAny(server, player.getUUID())) {
            player.displayClientMessage(
                    Component.translatable("message.restaurant67.domain.other_active"), true);
            return;
        }
        if (SorceryDomainManager.get(player.serverLevel()).deploy(player, open)) {
            // 展开领域是透支：道具进入惩罚冷却，期间加速消化不可用
            player.getCooldowns().addCooldown(SorceryRegistry.SORCERY_SPELL.get(),
                    SorceryDomainManager.DOMAIN_COOLDOWN_TICKS);
        }
    }

    /**
     * 站台专属：选楼层传送。
     * TODO(lead 接线)：StationManager 就绪后调用其楼层传送 API，
     * 当前为本地占位提示，不 import 尚不存在的 StationManager。
     */
    private static void stationFloor(ServerPlayer player, int floor) {
        MinecraftServer server = player.getServer();
        if (server != null && com.restaurant67.neoforge.station.StationManager.get(server).teleportToFloor(player, floor)) {
            return;
        }
        player.displayClientMessage(
                Component.translatable("message.restaurant67.sorcery.station_todo"), true);
    }

    /**
     * 站台专属：把上层食物传送过来。
     * TODO(lead 接线)：StationManager 就绪后调用其取食 API，当前为本地占位提示。
     */
    private static void stationFood(ServerPlayer player) {
        MinecraftServer server = player.getServer();
        if (server != null) {
            int n = com.restaurant67.neoforge.station.StationManager.get(server).stealFoodFromAbove(player);
            if (n > 0) {
                player.displayClientMessage(
                        Component.translatable("message.restaurant67.station.steal_ok", n), true);
                return;
            }
        }
        player.displayClientMessage(
                Component.translatable("message.restaurant67.sorcery.station_todo"), true);
    }
}
