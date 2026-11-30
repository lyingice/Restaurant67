package com.restaurant67.forge.station;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.restaurant67.common.R67Constants;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * DEV 测试指令：/r67station deploy|collapse|floor &lt;n&gt;|steal|info|cells|python|starve。
 */
@Mod.EventBusSubscriber(modid = R67Constants.MOD_ID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class StationCommands {

    private StationCommands() {
    }

    @SubscribeEvent
    public static void onRegisterCommands(RegisterCommandsEvent event) {
        CommandDispatcher<CommandSourceStack> dispatcher = event.getDispatcher();
        dispatcher.register(Commands.literal("r67station")
                .requires(src -> src.hasPermission(2))
                .then(Commands.literal("deploy").executes(ctx -> {
                    ServerPlayer player = ctx.getSource().getPlayerOrException();
                    boolean ok = StationManager.get(player.getServer()).deploy(player);
                    player.displayClientMessage(Component.literal(ok ? "站台已展开" : "展开失败"), false);
                    return ok ? 1 : 0;
                }))
                .then(Commands.literal("collapse").executes(ctx -> {
                    ServerPlayer player = ctx.getSource().getPlayerOrException();
                    boolean ok = StationManager.get(player.getServer()).collapseOwner(player.getServer(), player.getUUID());
                    player.displayClientMessage(Component.literal(ok ? "站台已溃散" : "无活跃站台"), false);
                    return ok ? 1 : 0;
                }))
                .then(Commands.literal("floor")
                        .then(Commands.argument("n", IntegerArgumentType.integer(0, StationTower.FLOORS - 1))
                                .executes(ctx -> {
                                    ServerPlayer player = ctx.getSource().getPlayerOrException();
                                    int n = IntegerArgumentType.getInteger(ctx, "n");
                                    boolean ok = StationManager.get(player.getServer()).teleportToFloor(player, n);
                                    return ok ? 1 : 0;
                                })))
                .then(Commands.literal("steal").executes(ctx -> {
                    ServerPlayer player = ctx.getSource().getPlayerOrException();
                    return StationManager.get(player.getServer()).stealFoodFromAbove(player);
                }))
                .then(Commands.literal("info").executes(ctx -> {
                    ServerPlayer player = ctx.getSource().getPlayerOrException();
                    StationManager.StationState state = StationManager.get(player.getServer())
                            .findStateFor(player.getUUID());
                    if (state == null) {
                        player.displayClientMessage(Component.literal("不在任何站台内"), false);
                        return 0;
                    }
                    StationManager.Captured record = state.captured.get(player.getUUID());
                    player.displayClientMessage(Component.literal(
                            "楼层=" + (record != null ? record.floor + 1 : "?")
                                    + " 平台楼层=" + (state.platformFloor + 1)
                                    + " 食物=" + state.grid.foodCount()
                                    + " 蟒=" + state.grid.pythonCount()), false);
                    return 1;
                }))
                .then(Commands.literal("cells").executes(ctx -> {
                    ServerPlayer player = ctx.getSource().getPlayerOrException();
                    StationManager.StationState state = StationManager.get(player.getServer())
                            .findStateFor(player.getUUID());
                    if (state == null) {
                        player.displayClientMessage(Component.literal("不在任何站台内"), false);
                        return 0;
                    }
                    for (int row = 0; row < StationFoodGrid.SIZE; row++) {
                        StringBuilder line = new StringBuilder("格 " + (row + 1) + ": ");
                        for (int col = 0; col < StationFoodGrid.SIZE; col++) {
                            line.append(state.grid.kind(row * StationFoodGrid.SIZE + col).name()).append(' ');
                        }
                        player.displayClientMessage(Component.literal(line.toString()), false);
                    }
                    return 1;
                }))
                // DEV：把本层九格食物清空 → 触发木碗变黄金巨蟒
                .then(Commands.literal("python").executes(ctx -> {
                    ServerPlayer player = ctx.getSource().getPlayerOrException();
                    StationManager.StationState state = StationManager.get(player.getServer())
                            .findStateFor(player.getUUID());
                    if (state == null) {
                        player.displayClientMessage(Component.literal("不在任何站台内"), false);
                        return 0;
                    }
                    int cell = state.grid.firstFood();
                    while (cell >= 0) {
                        state.grid.takeFood(cell);
                        cell = state.grid.firstFood();
                    }
                    int converted = state.grid.convertBowlsToUpgrades(
                            player.serverLevel().random, StationConfig.strawberryChance());
                    player.displayClientMessage(Component.literal(
                            "已转换 " + converted + " 格最终形态（黄金巨蟒/草莓塔，下个 tick 生成实体）"), false);
                    return converted;
                }))
                // DEV：立即触发一次饥饿处决
                .then(Commands.literal("starve").executes(ctx -> {
                    ServerPlayer player = ctx.getSource().getPlayerOrException();
                    StationManager.StationState state = StationManager.get(player.getServer())
                            .findStateFor(player.getUUID());
                    if (state == null) {
                        player.displayClientMessage(Component.literal("不在任何站台内"), false);
                        return 0;
                    }
                    StationManager.Captured record = state.captured.get(player.getUUID());
                    if (record == null) {
                        player.displayClientMessage(Component.literal("你不是被捕获者"), false);
                        return 0;
                    }
                    record.lastFedTick = player.level().getGameTime() - StationConfig.starveTimeoutTicks();
                    player.displayClientMessage(Component.literal("已把饥饿计时清零，下个检查点处决"), false);
                    return 1;
                })));
    }
}
