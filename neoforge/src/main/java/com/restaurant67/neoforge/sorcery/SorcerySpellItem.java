package com.restaurant67.neoforge.sorcery;

import com.restaurant67.neoforge.sorcery.network.SorceryNetwork;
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
 * 奇异法术物品（§E）：
 * 蹲下右键 → 打开客户端法术菜单（SorceryScreen）；
 * 普通右键 → 加速视野内目标的消化系统（喊话 + 反胃 + 饥饿）。
 */
public class SorcerySpellItem extends Item {

    public SorcerySpellItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        // 客户端只负责挥手动画
        if (level.isClientSide) {
            return InteractionResultHolder.sidedSuccess(stack, true);
        }
        if (!(level instanceof ServerLevel) || !(player instanceof ServerPlayer serverPlayer)) {
            return InteractionResultHolder.pass(stack);
        }
        if (player.isShiftKeyDown()) {
            // 蹲下右键：下发 GUI 上下文（客户端收到后打开/刷新菜单）
            SorceryNetwork.sendContextTo(serverPlayer);
            return InteractionResultHolder.success(stack);
        }
        // 惩罚冷却：领域展开后术式过载，基础功能（加速消化）暂时用不了
        if (serverPlayer.getCooldowns().isOnCooldown(stack.getItem())) {
            float left = serverPlayer.getCooldowns().getCooldownPercent(stack.getItem(), 0.0F);
            int seconds = Math.max(1,
                    (int) Math.ceil(left * SorceryDomainManager.DOMAIN_COOLDOWN_TICKS / 20.0F));
            serverPlayer.displayClientMessage(Component.translatable(
                    "message.restaurant67.sorcery.domain_cooldown", seconds), true);
            return InteractionResultHolder.fail(stack);
        }
        // 普通右键：加速消化系统
        SorceryCaster.castDigest(serverPlayer);
        return InteractionResultHolder.success(stack);
    }

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context,
                                List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("tooltip.restaurant67.sorcery.line1")
                .withStyle(ChatFormatting.LIGHT_PURPLE));
        tooltip.add(Component.translatable("tooltip.restaurant67.sorcery.line2")
                .withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("tooltip.restaurant67.sorcery.line3")
                .withStyle(ChatFormatting.DARK_GRAY));
        tooltip.add(Component.translatable("tooltip.restaurant67.sorcery.line4")
                .withStyle(ChatFormatting.DARK_GRAY));
    }

    @Override
    public boolean isFoil(ItemStack stack) {
        return true;
    }
}
