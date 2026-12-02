package com.restaurant67.neoforge.tyrancy;

import com.restaurant67.neoforge.intestine.IntestineManager;
import com.restaurant67.neoforge.tyrancy.network.TyrannyNetwork;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.GameType;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * 视角附身运行期状态（每个入侵者一份，不持久化）。
 *
 * <p>态：NONE / INTESTINE（在肠道）/ VIEWING（附身宿主视角）。
 * VIEWING：保存原 GameType 与肠道返回坐标，把玩家传送到宿主所在维度宿主坐标处，
 * 设 SPECTATOR，发 TyrannyViewPacket 让客户端把相机绑到宿主实体。
 * 右键循环 第一人称→第三人称→回肠道；蹲下右键彻底退出。
 *
 * <p>TODO(相机细节)：宿主实体跨维度同步到客户端可能有延迟，首包取不到实体时相机暂不绑定；
 * 后续可加客户端重试/服务端补包。
 */
public final class TyrannyViewManager {

    /** 视角：第一人称。 */
    public static final int PERSPECTIVE_FIRST = 0;
    /** 视角：第三人称背面。 */
    public static final int PERSPECTIVE_THIRD = 1;

    public static final int PHASE_NONE = 0;
    public static final int PHASE_INTESTINE = 1;
    public static final int PHASE_VIEWING = 2;

    /** 入侵者 UUID -> 视角态（运行期）。 */
    private static final Map<UUID, ViewState> STATES = new HashMap<>();

    private TyrannyViewManager() {
    }

    public static ViewState get(ServerPlayer player) {
        return STATES.get(player.getUUID());
    }

    /** enterBody 成功后：记录 INTESTINE 态，肠道返回坐标 = 玩家当前（肠道内）坐标。 */
    public static void enterIntestine(ServerPlayer player) {
        ViewState state = new ViewState();
        state.phase = PHASE_INTESTINE;
        state.originalGameType = player.gameMode.getGameModeForPlayer();
        captureReturnPos(player, state);
        STATES.put(player.getUUID(), state);
    }

    /** 进入宿主视角：传送玩家到宿主处、设旁观、发相机绑定包（第一人称）。 */
    public static void enterViewing(ServerPlayer player, LivingEntity host) {
        ViewState state = STATES.get(player.getUUID());
        if (state == null) {
            state = new ViewState();
            state.originalGameType = player.gameMode.getGameModeForPlayer();
            STATES.put(player.getUUID(), state);
        }
        if (state.phase != PHASE_VIEWING) {
            // 肠道返回坐标 = 进入视角前的当前坐标
            captureReturnPos(player, state);
        }
        state.hostId = host.getUUID();
        state.phase = PHASE_VIEWING;
        state.perspective = PERSPECTIVE_FIRST;
        if (host.level() instanceof ServerLevel hostLevel) {
            player.teleportTo(hostLevel, host.getX(), host.getY(), host.getZ(),
                    player.getYRot(), player.getXRot());
        }
        // 关键：不能用 SPECTATOR——旁观者模式下右键无法使用物品，
        // 会导致玩家既回不去肠道、也退不出视角，彻底卡死。
        // 改用冒险模式 + 无敌，既能自由右键退出，又不会干扰战斗。
        player.setGameMode(GameType.ADVENTURE);
        player.setInvulnerable(true);
        state.invulnerableApplied = true;
        TyrannyNetwork.sendView(player, host.getId(), PERSPECTIVE_FIRST);
        player.displayClientMessage(
                Component.translatable("message.restaurant67.tyranny.view_first"), true);
    }

    /** VIEWING 中右键循环：第一人称→第三人称→回到肠道。 */
    public static void cycle(ServerPlayer player) {
        ViewState state = STATES.get(player.getUUID());
        if (state == null || state.phase != PHASE_VIEWING) {
            return;
        }
        if (state.perspective == PERSPECTIVE_FIRST) {
            LivingEntity host = state.hostId == null ? null
                    : IntestineManager.resolveHost(player.getServer(), state.hostId);
            if (host == null || !host.isAlive()) {
                returnToIntestine(player);
                return;
            }
            state.perspective = PERSPECTIVE_THIRD;
            TyrannyNetwork.sendView(player, host.getId(), PERSPECTIVE_THIRD);
            player.displayClientMessage(
                    Component.translatable("message.restaurant67.tyranny.view_third"), true);
        } else {
            returnToIntestine(player);
        }
    }

    /** 回到肠道：传送回肠道返回坐标、还原 GameType、相机还原为自己。 */
    public static void returnToIntestine(ServerPlayer player) {
        ViewState state = STATES.get(player.getUUID());
        if (state == null) {
            return;
        }
        ServerLevel dest = levelByKey(player.getServer(), state.returnDim);
        if (dest != null) {
            player.teleportTo(dest, state.returnX, state.returnY, state.returnZ,
                    player.getYRot(), player.getXRot());
        }
        restoreMode(player, state);
        state.phase = PHASE_INTESTINE;
        state.perspective = PERSPECTIVE_FIRST;
        TyrannyNetwork.sendView(player, -1, PERSPECTIVE_FIRST);
        player.displayClientMessage(
                Component.translatable("message.restaurant67.tyranny.back_intestine"), true);
    }

    /** 彻底退出：exitBody 传回宿主位置、还原 GameType、相机还原、清状态。 */
    public static void fullExit(ServerPlayer player) {
        ViewState state = STATES.remove(player.getUUID());
        IntestineManager.get(player.serverLevel()).exitBody(player);
        if (state != null) {
            restoreMode(player, state);
        }
        TyrannyNetwork.sendView(player, -1, PERSPECTIVE_FIRST);
    }

    /** 领域溃散：还原视角/GameType，若该 owner 在肠道则强制 exitBody。 */
    public static void onCollapse(MinecraftServer server, ServerPlayer owner) {
        ViewState state = STATES.remove(owner.getUUID());
        if (state != null) {
            restoreMode(owner, state);
        }
        TyrannyNetwork.sendView(owner, -1, PERSPECTIVE_FIRST);
        IntestineManager intestine = IntestineManager.get(server.overworld());
        if (intestine.isInIntestine(owner)) {
            intestine.exitBody(owner);
        }
    }

    /** 登出：还原 GameType（避免以旁观模式重登），清运行期态。 */
    public static void onLogout(ServerPlayer player) {
        ViewState state = STATES.remove(player.getUUID());
        if (state != null) {
            restoreMode(player, state);
        }
    }

    /** 还原游戏模式与无敌标记（进入视角时临时加的无敌必须清掉）。 */
    private static void restoreMode(ServerPlayer player, ViewState state) {
        player.setGameMode(state.originalGameType);
        if (state.invulnerableApplied) {
            player.setInvulnerable(false);
            state.invulnerableApplied = false;
        }
    }

    private static void captureReturnPos(ServerPlayer player, ViewState state) {
        state.returnDim = player.serverLevel().dimension().location().toString();
        state.returnX = player.getX();
        state.returnY = player.getY();
        state.returnZ = player.getZ();
    }

    private static ServerLevel levelByKey(MinecraftServer server, String dimension) {
        if (dimension == null) {
            return server.overworld();
        }
        ServerLevel level = server.getLevel(ResourceKey.create(
                Registries.DIMENSION, ResourceLocation.parse(dimension)));
        return level != null ? level : server.overworld();
    }

    /** 单个入侵者的视角态。 */
    public static final class ViewState {
        public int phase = PHASE_NONE;
        GameType originalGameType = GameType.SURVIVAL;
        /** 进入视角时是否临时加了无敌（退出时必须还原）。 */
        boolean invulnerableApplied;
        String returnDim;
        double returnX;
        double returnY;
        double returnZ;
        UUID hostId;
        int perspective = PERSPECTIVE_FIRST;
    }
}
