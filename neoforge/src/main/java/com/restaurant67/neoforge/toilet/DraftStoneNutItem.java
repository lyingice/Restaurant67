package com.restaurant67.neoforge.toilet;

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
 * 扎啤石螺母领域展开道具（EXPANSION §F）。
 *
 * <p>普通右键 = 封闭式公厕领域（注册 SealedRegions 结界球）；
 * 蹲下右键 = 开放式（半径×2、无结界）。展开瞬间对视野内/范围内目标施加必中术式：
 * 生成公厕实体并把被命中者硬控在马桶上（施加前查 SureHitNeutralizer）。
 */
public class DraftStoneNutItem extends Item {

    /** 物品冷却（tick）：1200 = 60 秒。 */
    public static final int COOLDOWN_TICKS = 1200;

    public DraftStoneNutItem(Properties properties) {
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
                    Component.translatable("message.restaurant67.toilet.cooldown"), true);
            return InteractionResultHolder.fail(stack);
        }
        // 全局（跨维度）唯一：每玩家至多一个公厕领域
        if (ToiletDomainManager.hasActiveGlobal(serverPlayer.getServer(), serverPlayer.getUUID())) {
            serverPlayer.displayClientMessage(
                    Component.translatable("message.restaurant67.toilet.already_active"), true);
            return InteractionResultHolder.fail(stack);
        }

        // 潜行右键 = 开放式（半径×2、无结界）；普通右键 = 封闭式
        boolean open = player.isShiftKeyDown();
        if (!ToiletDomainManager.get(serverLevel).deploy(serverPlayer, serverLevel, open)) {
            serverPlayer.displayClientMessage(
                    Component.translatable("message.restaurant67.toilet.already_active"), true);
            return InteractionResultHolder.fail(stack);
        }
        serverPlayer.getCooldowns().addCooldown(this, COOLDOWN_TICKS);
        return InteractionResultHolder.success(stack);
    }

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("tooltip.restaurant67.toilet.line1")
                .withStyle(ChatFormatting.GOLD));
        tooltip.add(Component.translatable("tooltip.restaurant67.toilet.line2")
                .withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("tooltip.restaurant67.toilet.line3")
                .withStyle(ChatFormatting.DARK_GRAY));
    }

    @Override
    public boolean isFoil(ItemStack stack) {
        return true;
    }
}
