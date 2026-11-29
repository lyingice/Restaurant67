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
 * DEV 测试指令：/r67station deploy|collapse|floor &lt;n&gt;|steal|info。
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
                                    + " 食物=" + state.food.size()), false);
                    return 1;
                })));
    }
}
