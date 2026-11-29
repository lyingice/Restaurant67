package com.restaurant67.neoforge;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

import java.util.List;

/**
 * 简易领域符（#4）：右键激活玩家自身的简易领域，期间可中和术式必中。
 */
public class SimpleDomainTalismanItem extends Item {

    /** 物品冷却（tick）：1200 = 60 秒。 */
    public static final int COOLDOWN_TICKS = 1200;

    public SimpleDomainTalismanItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        // 客户端只负责挥手动画
        if (level.isClientSide) {
            return InteractionResultHolder.sidedSuccess(stack, true);
        }
        if (!(level instanceof ServerLevel serverLevel) || !(player instanceof ServerPlayer serverPlayer)) {
            return InteractionResultHolder.pass(stack);
        }
        if (serverPlayer.getCooldowns().isOnCooldown(this)) {
            serverPlayer.displayClientMessage(
                    Component.translatable("message.restaurant67.simple_domain_cooldown"), true);
            return InteractionResultHolder.fail(stack);
        }

        SimpleDomainManager manager = SimpleDomainManager.get(serverLevel);
        if (!manager.activate(serverPlayer)) {
            serverPlayer.displayClientMessage(
                    Component.translatable("message.restaurant67.simple_domain_active"), true);
            return InteractionResultHolder.fail(stack);
        }

        serverPlayer.getCooldowns().addCooldown(this, COOLDOWN_TICKS);
        serverPlayer.displayClientMessage(
                Component.translatable("message.restaurant67.simple_domain_on"), true);
        serverLevel.playSound(null, serverPlayer.getX(), serverPlayer.getY(), serverPlayer.getZ(),
                R67Sounds.DOMAIN_OPEN.get(), SoundSource.PLAYERS, 0.8F, 1.4F);
        return InteractionResultHolder.success(stack);
    }

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context,
                                List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("tooltip.restaurant67.simple_domain.line1")
                .withStyle(ChatFormatting.WHITE));
        tooltip.add(Component.translatable("tooltip.restaurant67.simple_domain.line2")
                .withStyle(ChatFormatting.GRAY));
    }
}
