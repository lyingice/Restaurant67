package com.restaurant67.neoforge;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

import java.util.List;

/**
 * 落花之情符（#5）：右键授予自身「落花之情」效果，期间自动抵消术式必中。
 */
public class FallingBlossomCharmItem extends Item {

    /** 效果持续时间（tick）：1200 = 60 秒。 */
    public static final int DURATION_TICKS = 1200;
    /** 物品冷却（tick）：2400 = 120 秒，避免无缝续接。 */
    public static final int COOLDOWN_TICKS = 2400;

    public FallingBlossomCharmItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        // 客户端只负责挥手动画
        if (level.isClientSide) {
            return InteractionResultHolder.sidedSuccess(stack, true);
        }
        if (!(player instanceof ServerPlayer serverPlayer)) {
            return InteractionResultHolder.pass(stack);
        }
        if (serverPlayer.getCooldowns().isOnCooldown(this)) {
            serverPlayer.displayClientMessage(
                    Component.translatable("message.restaurant67.falling_blossom_cooldown"), true);
            return InteractionResultHolder.fail(stack);
        }

        // 持有落花之情效果期间免疫必中（SureHitNeutralizer 直接检查该效果）；
        // 1.21.1 的 MobEffectInstance 接收 Holder，DeferredHolder 可直接传入
        serverPlayer.addEffect(new MobEffectInstance(
                R67Effects.FALLING_BLOSSOM, DURATION_TICKS, 0, false, true, true));
        serverPlayer.getCooldowns().addCooldown(this, COOLDOWN_TICKS);
        serverPlayer.displayClientMessage(
                Component.translatable("message.restaurant67.falling_blossom_on"), true);
        serverPlayer.level().playSound(null, serverPlayer.getX(), serverPlayer.getY(), serverPlayer.getZ(),
                R67Sounds.DOMAIN_OPEN.get(), SoundSource.PLAYERS, 0.5F, 1.8F);
        return InteractionResultHolder.success(stack);
    }

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context,
                                List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("tooltip.restaurant67.falling_blossom.line1")
                .withStyle(ChatFormatting.LIGHT_PURPLE));
        tooltip.add(Component.translatable("tooltip.restaurant67.falling_blossom.line2")
                .withStyle(ChatFormatting.GRAY));
    }
}
