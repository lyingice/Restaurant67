package com.restaurant67.neoforge.tyrancy;

import com.restaurant67.neoforge.intestine.IntestineManager;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

import java.util.List;

/**
 * 横行霸道领域展开道具（EXPANSION §B）。
 *
 * <p>服务端 use() 分支：
 * <ol>
 *   <li>已在宿主视角 VIEWING：右键循环 第一人称→第三人称→回肠道；蹲下右键彻底退出；</li>
 *   <li>在肠道内：右键进入/切换宿主视角；蹲下右键彻底退出（exitBody + 溃散领域）；</li>
 *   <li>已有活跃领域：右键射线取目标 enterBody；蹲下右键手动溃散；</li>
 *   <li>无领域：展开领域（蹲下=开放式半径×2 无结界，普通=封闭式半径16 注册 SealedRegions）。</li>
 * </ol>
 *
 * <p>必中作用于自身：速度提升（施加前查 SureHitNeutralizer）。
 * 蚁人化：deploy 时自动选取宿主并送入其肠道（1.21.1 用 Attributes.SCALE 缩小到 0.25）。
 */
public class TyrannyTalismanItem extends Item {

    /** 射线取目标的最大距离（格）。 */
    private static final double TARGET_RANGE = 32.0D;

    public TyrannyTalismanItem(Properties properties) {
        super(properties);
    }

    /** 常驻附魔光效。 */
    @Override
    public boolean isFoil(ItemStack stack) {
        return true;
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
        TyrannyDomainManager domains = TyrannyDomainManager.get(serverLevel);
        IntestineManager intestine = IntestineManager.get(serverLevel);
        boolean sneaking = serverPlayer.isShiftKeyDown();

        // (0) 处于宿主视角 VIEWING：右键循环视角，蹲下彻底退出
        TyrannyViewManager.ViewState view = TyrannyViewManager.get(serverPlayer);
        if (view != null && view.phase == TyrannyViewManager.PHASE_VIEWING) {
            if (sneaking) {
                fullExit(serverPlayer, domains);
            } else {
                TyrannyViewManager.cycle(serverPlayer);
            }
            return InteractionResultHolder.success(stack);
        }

        // (1) 在肠道内：右键进入宿主视角，蹲下彻底退出
        if (intestine.isInIntestine(serverPlayer)) {
            if (sneaking) {
                fullExit(serverPlayer, domains);
                return InteractionResultHolder.success(stack);
            }
            LivingEntity host = intestine.getHost(serverPlayer);
            if (host == null || !host.isAlive()) {
                serverPlayer.displayClientMessage(
                        Component.translatable("message.restaurant67.tyranny.host_gone"), true);
                return InteractionResultHolder.fail(stack);
            }
            TyrannyViewManager.enterViewing(serverPlayer, host);
            return InteractionResultHolder.success(stack);
        }

        // (2) 已有活跃领域：右键进入目标体内，蹲下手动溃散
        if (domains.hasActive(serverPlayer.getUUID())) {
            if (sneaking) {
                domains.collapseOwner(serverPlayer.getServer(), serverPlayer.getUUID(),
                        "message.restaurant67.tyranny.collapsed");
                return InteractionResultHolder.success(stack);
            }
            // 已有领域时按视野目标手动进入（deploy 已自动尝试过一次宿主进入）
            LivingEntity target = TyrannyTargeting.findTarget(serverPlayer, TARGET_RANGE);
            if (target == null) {
                serverPlayer.displayClientMessage(
                        Component.translatable("message.restaurant67.tyranny.no_target"), true);
                return InteractionResultHolder.fail(stack);
            }
            if (intestine.enterBody(serverPlayer, target)) {
                // 成功后记录肠道返回坐标 = 玩家当前（肠道内）坐标，进入 INTESTINE 态
                TyrannyViewManager.enterIntestine(serverPlayer);
            } else {
                serverPlayer.displayClientMessage(
                        Component.translatable("message.restaurant67.tyranny.enter_failed"), true);
                return InteractionResultHolder.fail(stack);
            }
            return InteractionResultHolder.success(stack);
        }

        // (3) 无领域：展开（蹲下=开放式，普通=封闭式）
        if (domains.deploy(serverPlayer, sneaking)) {
            return InteractionResultHolder.success(stack);
        }
        return InteractionResultHolder.fail(stack);
    }

    /** 彻底退出：优先走领域溃散（内部强制 exitBody + 还原视角/速度）；无领域时直接 fullExit。 */
    private static void fullExit(ServerPlayer player, TyrannyDomainManager domains) {
        if (!domains.collapseOwner(player.getServer(), player.getUUID(),
                "message.restaurant67.tyranny.collapsed")) {
            TyrannyViewManager.fullExit(player);
        }
    }

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context,
                                List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("tooltip.restaurant67.tyranny.line1")
                .withStyle(ChatFormatting.WHITE));
        tooltip.add(Component.translatable("tooltip.restaurant67.tyranny.line2")
                .withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("tooltip.restaurant67.tyranny.line3")
                .withStyle(ChatFormatting.GRAY));
    }
}
