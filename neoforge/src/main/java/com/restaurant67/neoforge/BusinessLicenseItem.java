package com.restaurant67.neoforge;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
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
import java.util.UUID;

/**
 * 67营业执照：右键展开领域。冷却（持久化）与活跃领域（全局唯一）双重限制。
 */
public class BusinessLicenseItem extends Item {

    public BusinessLicenseItem(Properties properties) {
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

        MinecraftServer server = serverPlayer.getServer();
        if (server == null) {
            return InteractionResultHolder.pass(stack);
        }
        UUID ownerId = serverPlayer.getUUID();

        // Fix A：全局（跨维度）活跃判定，每玩家至多 1 个领域
        if (DomainManager.hasActiveGlobal(server, ownerId)) {
            serverPlayer.displayClientMessage(
                    Component.translatable("message.restaurant67.already_active"), true);
            return InteractionResultHolder.fail(stack);
        }

        // Fix D：持久化冷却判定（存于 overworld manager，退出重连同样有效）
        long remainingTicks = DomainManager.getCooldownRemaining(server, ownerId);
        if (remainingTicks > 0L) {
            // 按剩余 tick 精确换算秒数，避免退出重连后读不到 vanilla 冷却
            int seconds = Math.max(1, (int) Math.ceil(remainingTicks / 20.0D));
            serverPlayer.displayClientMessage(
                    Component.translatable("message.restaurant67.on_cooldown", seconds), true);
            return InteractionResultHolder.fail(stack);
        }

        // 站台内禁止展开领域
        if (com.restaurant67.neoforge.station.StationManager.isPlayerInStation(serverPlayer)) {
            serverPlayer.displayClientMessage(
                    Component.translatable("message.restaurant67.domain.no_domain_in_station"), true);
            return InteractionResultHolder.fail(stack);
        }

        // 跨模块互斥：已经有别的领域展开时不允许再叠一个
        if (DomainLocks.hasAny(server, ownerId)) {
            serverPlayer.displayClientMessage(
                    Component.translatable("message.restaurant67.domain.other_active"), true);
            return InteractionResultHolder.fail(stack);
        }

        // 潜行右键 = 开放式领域（范围×2、无结界）；普通右键 = 封闭领域
        boolean open = player.isShiftKeyDown();

        DomainManager manager = DomainManager.get(serverLevel);
        if (!manager.deploy(serverPlayer, serverLevel, open)) {
            // Fix E：区分已有领域与维度满员
            if (DomainManager.hasActiveGlobal(server, ownerId)) {
                serverPlayer.displayClientMessage(
                        Component.translatable("message.restaurant67.already_active"), true);
            } else {
                serverPlayer.displayClientMessage(
                        Component.translatable("message.restaurant67.domain_full"), true);
            }
            return InteractionResultHolder.fail(stack);
        }

        return InteractionResultHolder.success(stack);
    }

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context,
                                List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("tooltip.restaurant67.license.line1")
                .withStyle(ChatFormatting.GOLD));
        tooltip.add(Component.translatable("tooltip.restaurant67.license.line2")
                .withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("tooltip.restaurant67.license.line3")
                .withStyle(ChatFormatting.DARK_GRAY));
    }

    @Override
    public boolean isFoil(ItemStack stack) {
        return true;
    }
}
