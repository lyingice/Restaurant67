package com.restaurant67.neoforge;

import com.mojang.authlib.GameProfile;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameType;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
@EventBusSubscriber(modid = com.restaurant67.common.R67Constants.MOD_ID, bus = EventBusSubscriber.Bus.GAME)
public final class R67DebugCommands {

    /** 假玩家名字 -> 实例；用于 clear 与重复部署。 */
    private static final java.util.Map<String, ServerPlayer> FAKES = new java.util.LinkedHashMap<>();
    /** 正在做视角演出的玩家 -> 演出状态。 */
    private static final java.util.Map<java.util.UUID, Show> SHOWS = new java.util.HashMap<>();

    private R67DebugCommands() {
    }

    @SubscribeEvent
    public static void onRegisterCommands(RegisterCommandsEvent event) {
        CommandDispatcher<CommandSourceStack> d = event.getDispatcher();

        var fastclose = Commands.literal("fastclose").executes(ctx -> {
            ServerPlayer player = ctx.getSource().getPlayerOrException();
            int closed = fastCloseAll(player);
            player.displayClientMessage(Component.literal(
                    closed > 0 ? "领域正在快速收起（30 倍速）" : "你当前没有领域"), true);
            return closed;
        });

        var clear = Commands.literal("clear").executes(ctx -> {
            int n = clearFakes(ctx.getSource().getServer());
            ctx.getSource().sendSuccess(() -> Component.literal("已清除 " + n + " 个假玩家"), false);
            return n;
        });
        var byType = Commands.argument("type", StringArgumentType.word())
                .executes(ctx -> spawnFake(ctx.getSource(),
                        StringArgumentType.getString(ctx, "type"), null));
        var byName = Commands.argument("name", StringArgumentType.word())
                .executes(ctx -> spawnFake(ctx.getSource(),
                        StringArgumentType.getString(ctx, "type"),
                        StringArgumentType.getString(ctx, "name")));
        byType.then(byName);
        var fake = Commands.literal("fake").requires(src -> src.hasPermission(2));
        fake.then(clear);
        fake.then(byType);

        var showcase = Commands.literal("showcase").executes(ctx ->
                startShowcase(ctx.getSource().getPlayerOrException()));
        var stop = Commands.literal("stop").executes(ctx -> {
            stopShow(ctx.getSource().getPlayerOrException());
            return 1;
        });
        var cam = Commands.literal("cam").requires(src -> src.hasPermission(2));
        cam.then(showcase);
        cam.then(stop);

        var fakeinfo = Commands.literal("fakeinfo").requires(src -> src.hasPermission(2)).executes(ctx -> {
            StringBuilder sb = new StringBuilder("假玩家: ");
            FAKES.forEach((n, p) -> sb.append(n).append("@")
                    .append(p.blockPosition().toShortString()).append(' '));
            ctx.getSource().sendSuccess(() -> Component.literal(sb.toString()), false);
            return FAKES.size();
        });

        var root = Commands.literal("r67");
        root.then(fastclose);
        root.then(fake);
        root.then(cam);
        root.then(fakeinfo);
        d.register(root);
    }
    // ---------------- 快速关闭 ----------------

    /** 把该玩家身上所有类型的领域都切成「快速关闭」。 */
    public static int fastCloseAll(ServerPlayer player) {
        ServerLevel level = player.serverLevel();
        int closed = 0;
        if (DomainManager.get(level).startFastClose(level, player.getUUID())) {
            closed++;
        }
        if (com.restaurant67.neoforge.toilet.ToiletDomainManager.get(level)
                .startFastClose(level, player.getUUID())) {
            closed++;
        }
        if (com.restaurant67.neoforge.sorcery.SorceryDomainManager.get(level)
                .startFastClose(level, player.getUUID())) {
            closed++;
        }
        if (com.restaurant67.neoforge.station.StationManager.get(level)
                .hasActive(player.getUUID())) {
            com.restaurant67.neoforge.station.StationManager.get(level)
                    .collapseOwn(player, "message.restaurant67.station.collapsed");
            closed++;
        }
        return closed;
    }

    // ---------------- 假玩家 ----------------

    private static ServerPlayer fake(ServerLevel level, String name) {
        GameProfile profile = new GameProfile(
                java.util.UUID.nameUUIDFromBytes(("R67Fake:" + name).getBytes()), name);
        return FakePlayerFactory.get(level, profile);
    }

    /** 生成（或复用）一个假玩家并在执行者附近展开指定领域。 */
    private static int spawnFake(CommandSourceStack source, String type, String name) {
        ServerPlayer caller = source.getPlayer();
        ServerLevel level = source.getServer().overworld();
        if (caller != null) {
            level = caller.serverLevel();
        }
        String id = name != null ? name : ("bot_" + FAKES.size());
        final ServerLevel spawnLevel = level;
        ServerPlayer fake = FAKES.computeIfAbsent(id, k -> fake(spawnLevel, "R67_" + k));
        // 围绕执行者呈环状摆放，相邻两个必然重叠（用于测对撞）
        double angle = FAKES.size() * (Math.PI * 2.0D / 5.0D);
        double bx = (caller != null ? caller.getX() : level.getSharedSpawnPos().getX()) + Math.cos(angle) * 8.0D;
        double bz = (caller != null ? caller.getZ() : level.getSharedSpawnPos().getZ()) + Math.sin(angle) * 8.0D;
        double by = caller != null ? caller.getY() : level.getSharedSpawnPos().getY();
        fake.moveTo(bx, by, bz, 0.0F, 0.0F);

        boolean ok;
        switch (type.toLowerCase(java.util.Locale.ROOT)) {
            case "restaurant67", "67" -> ok = DomainManager.get(level).deploy(fake, level, false);
            case "gauntlet", "手套" -> ok = com.restaurant67.neoforge.toilet.ToiletDomainManager.get(level)
                    .deploy(fake, level, false);
            case "sorcery", "法术" -> ok = com.restaurant67.neoforge.sorcery.SorceryDomainManager.get(level)
                    .deploy(fake, false);
            default -> {
                source.sendFailure(Component.literal("未知领域类型: " + type
                        + "（可用 restaurant67 / gauntlet / sorcery）"));
                return 0;
            }
        }
        source.sendSuccess(() -> Component.literal(
                (ok ? "假玩家 " + id + " 已展开 " + type : "展开失败（可能已有领域）")), false);
        return ok ? 1 : 0;
    }

    private static int clearFakes(MinecraftServer server) {
        // 直接丢弃假玩家即可：各领域的 tick 检测到 owner 不在玩家列表会自动溃散
        int n = 0;
        for (ServerPlayer fake : FAKES.values()) {
            fake.discard();
            n++;
        }
        FAKES.clear();
        return n;
    }

    // ---------------- 视角演出 ----------------

    /** 演出状态：镜头表 + 当前段 + 起始 tick + 原游戏模式。 */
    private static final class Show {
        final java.util.List<double[]> shots = new java.util.ArrayList<>();
        int index;
        long nextSwitchTick;
        GameType originalMode = GameType.SURVIVAL;
    }

    /** 收集所有活跃领域，生成「远景 → 逐个特写 → 合并远景」的镜头表并开始演出。 */
    private static int startShowcase(ServerPlayer viewer) {
        ServerLevel level = viewer.serverLevel();
        Show show = new Show();
        java.util.List<com.restaurant67.neoforge.DomainClash.Snapshot> domains =
                com.restaurant67.neoforge.DomainClash.collect(level);
        if (domains.isEmpty()) {
            viewer.displayClientMessage(Component.literal("附近没有活跃领域，先展开一个再演出"), true);
            return 0;
        }
        double cx = 0, cy = 0, cz = 0;
        for (var s : domains) {
            cx += s.cx();
            cy += s.cy();
            cz += s.cz();
        }
        cx /= domains.size();
        cy /= domains.size();
        cz /= domains.size();
        double spread = 0;
        for (var s : domains) {
            spread = Math.max(spread, Math.hypot(s.cx() - cx, s.cz() - cz) + s.radius());
        }
        // 镜头 0：远景总览（高处俯看）
        show.shots.add(new double[]{cx, cy + spread * 1.2D + 12.0D, cz - spread * 1.8D - 10.0D,
                cx, cy, cz});
        // 镜头 1..n：逐个特写
        for (var s : domains) {
            show.shots.add(new double[]{s.cx() + s.radius() * 0.9D, s.cy() + 3.0D, s.cz() + s.radius() * 0.9D,
                    s.cx(), s.cy() + 1.0D, s.cz()});
        }
        // 最后一个镜头：合并后的远景
        show.shots.add(new double[]{cx + spread * 1.6D, cy + spread * 0.9D + 8.0D, cz - spread * 1.6D,
                cx, cy, cz});

        show.originalMode = viewer.gameMode.getGameModeForPlayer();
        viewer.setGameMode(GameType.SPECTATOR);
        show.nextSwitchTick = level.getGameTime();
        SHOWS.put(viewer.getUUID(), show);
        applyShot(viewer, show, 0);
        viewer.displayClientMessage(Component.literal("视角演出开始（" + show.shots.size()
                + " 个镜头），/r67 cam stop 结束"), true);
        return 1;
    }

    private static void applyShot(ServerPlayer viewer, Show show, int index) {
        double[] shot = show.shots.get(index);
        float yaw = (float) Math.toDegrees(Math.atan2(shot[3] - shot[0], shot[5] - shot[2])) - 90.0F;
        double dz = shot[4] - shot[1];
        double dist = Math.hypot(shot[3] - shot[0], shot[5] - shot[2]);
        float pitch = (float) -Math.toDegrees(Math.atan2(dz, dist));
        viewer.teleportTo((ServerLevel) viewer.level(), shot[0], shot[1], shot[2], yaw, pitch);
    }

    private static void stopShow(ServerPlayer viewer) {
        Show show = SHOWS.remove(viewer.getUUID());
        if (show != null) {
            viewer.setGameMode(show.originalMode);
            viewer.displayClientMessage(Component.literal("视角演出结束"), true);
        }
    }

    /** 每 tick 推进演出镜头。 */
    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        MinecraftServer server = event.getServer();
        if (SHOWS.isEmpty()) {
            return;
        }
        long now = server.overworld().getGameTime();
        for (var entry : new java.util.ArrayList<>(SHOWS.entrySet())) {
            ServerPlayer viewer = server.getPlayerList().getPlayer(entry.getKey());
            Show show = entry.getValue();
            if (viewer == null) {
                SHOWS.remove(entry.getKey());
                continue;
            }
            if (now < show.nextSwitchTick) {
                continue;
            }
            show.index++;
            if (show.index >= show.shots.size()) {
                stopShow(viewer);
                continue;
            }
            applyShot(viewer, show, show.index);
            show.nextSwitchTick = now + 70L;
        }
    }
}