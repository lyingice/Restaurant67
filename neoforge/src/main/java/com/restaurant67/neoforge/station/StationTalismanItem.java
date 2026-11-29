package com.restaurant67.neoforge.station;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

import java.util.List;

/**
 * 饥饿站台领域展开道具：右键在站台 pocket 维度展开垂直塔楼并捕获附近实体。
 */
public class StationTalismanItem extends Item {

    public StationTalismanItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (level.isClientSide) {
            return InteractionResultHolder.sidedSuccess(stack, true);
        }
        if (!(level instanceof ServerLevel serverLevel) || !(player instanceof ServerPlayer serverPlayer)) {
            return InteractionResultHolder.pass(stack);
        }
        if (serverPlayer.getCooldowns().isOnCooldown(this)) {
            serverPlayer.displayClientMessage(
                    Component.translatable("message.restaurant67.station.cooldown"), true);
            return InteractionResultHolder.fail(stack);
        }
        StationManager manager = StationManager.get(serverLevel);
        if (manager.hasActive(serverPlayer.getUUID())) {
            serverPlayer.displayClientMessage(
                    Component.translatable("message.restaurant67.station.active"), true);
            return InteractionResultHolder.fail(stack);
        }
        if (!manager.deploy(serverPlayer)) {
            return InteractionResultHolder.fail(stack);
        }
        serverPlayer.getCooldowns().addCooldown(this, StationConfig.cooldownTicks());
        serverPlayer.displayClientMessage(
                Component.translatable("message.restaurant67.station.deploy"), true);
        return InteractionResultHolder.success(stack);
    }

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("tooltip.restaurant67.station.line1").withStyle(ChatFormatting.WHITE));
        tooltip.add(Component.translatable("tooltip.restaurant67.station.line2").withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("tooltip.restaurant67.station.line3").withStyle(ChatFormatting.DARK_GRAY));
    }
}
