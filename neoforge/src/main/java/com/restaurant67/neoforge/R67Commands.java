package com.restaurant67.neoforge;

import com.mojang.brigadier.CommandDispatcher;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

/**
 * DEV 测试指令：/r67 clearcooldown 立即清除自身持久化冷却。
 */
@EventBusSubscriber(modid = Restaurant67Mod.MODID)
public class R67Commands {

    @SubscribeEvent
    public static void onRegisterCommands(RegisterCommandsEvent event) {
        CommandDispatcher<CommandSourceStack> dispatcher = event.getDispatcher();
        dispatcher.register(Commands.literal("r67")
                .then(Commands.literal("clearcooldown")
                        .requires(src -> src.hasPermission(2))
                        .executes(ctx -> {
                            ServerPlayer player = ctx.getSource().getPlayerOrException();
                            DomainManager.get(ctx.getSource().getServer().overworld())
                                    .clearCooldown(player.getUUID());
                            player.displayClientMessage(
                                    Component.translatable("message.restaurant67.cooldown_cleared"), false);
                            return 1;
                        })));
    }
}
