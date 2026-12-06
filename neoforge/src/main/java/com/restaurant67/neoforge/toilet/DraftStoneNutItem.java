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
import net.minecraft.server.MinecraftServer;

/**
 * 无限手套（物品 id 仍为 draft_stone_nut，保持存档兼容）。
 *
 * <p>普通右键 = 展开封闭式领域（注册 SealedRegions 结界球）；蹲下右键 = 开放式（半径 ×2、无结界）。
 * 领域已在场时普通右键 = 立即打响指（手动结算一次）。
 *
 * <p>每次发动（展开领域/打响指）前都先做一次「灭建国人脸识别」：
 * 失败则本次术式完全不生效，并给手套追加一段锁定冷却；成功则照常发动并播报「欢迎回来，灭建国」。
 * 概率/间隔/半径/时长/冷却全部走 {@link ToiletConfig}（不改 R67Config）。
 */
public class DraftStoneNutItem extends Item {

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

        // 站台内禁止展开领域
        if (com.restaurant67.neoforge.station.StationManager.isPlayerInStation(serverPlayer)) {
            serverPlayer.displayClientMessage(
                    Component.translatable("message.restaurant67.domain.no_domain_in_station"), true);
            return InteractionResultHolder.fail(stack);
        }

        // 跨模块互斥：只在「即将展开新领域」时拦；已在打手势/打响指时不受影响
        MinecraftServer server = serverPlayer.getServer();
        if (server != null
                && !com.restaurant67.neoforge.toilet.ToiletDomainManager.hasActiveGlobal(server, serverPlayer.getUUID())
                && com.restaurant67.neoforge.DomainLocks.hasAny(server, serverPlayer.getUUID())) {
            serverPlayer.displayClientMessage(
                    Component.translatable("message.restaurant67.domain.other_active"), true);
            return InteractionResultHolder.fail(stack);
        }

        // 潜行右键 = 开放式（半径 ×2、无结界）；普通右键 = 封闭式 / 打响指
        boolean open = player.isShiftKeyDown();
        ToiletDomainManager.CastResult result =
                ToiletDomainManager.get(serverLevel).cast(serverPlayer, serverLevel, open);
        switch (result) {
            case DEPLOYED:
                // 展开本身不进冷却，冷却在领域结束时施加
                return InteractionResultHolder.success(stack);
            case SNAPPED:
                serverPlayer.getCooldowns().addCooldown(this, ToiletConfig.cooldownTicks());
                return InteractionResultHolder.success(stack);
            case NO_TARGET:
                serverPlayer.displayClientMessage(
                        Component.translatable("message.restaurant67.toilet.no_target"), true);
                return InteractionResultHolder.success(stack);
            case FACE_FAILED:
                // 人脸识别未通过：本次术式不生效，并追加一段锁定冷却
                serverPlayer.getCooldowns().addCooldown(this,
                        ToiletConfig.faceRecognitionLockoutTicks());
                return InteractionResultHolder.fail(stack);
            case NOT_AVAILABLE:
            default:
                serverPlayer.displayClientMessage(
                        Component.translatable("message.restaurant67.toilet.already_active"), true);
                return InteractionResultHolder.fail(stack);
        }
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
