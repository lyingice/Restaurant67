package com.restaurant67.neoforge.tyrancy;

import com.restaurant67.neoforge.intestine.IntestineManager;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

import java.util.List;
import com.restaurant67.neoforge.DomainLocks;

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
    /** 进入体内所需距离：贴到目标背后 2 格内。 */
    private static final double BACK_RANGE = 2.0D;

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
            // 已有领域：必须站到「领域内、2 格范围内、目标背后」才进得去
            LivingEntity target = findBackTarget(domains, serverPlayer);
            if (target == null) {
                serverPlayer.displayClientMessage(
                        Component.translatable("message.restaurant67.tyranny.need_behind",
                                (int) BACK_RANGE), true);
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
        if (com.restaurant67.neoforge.station.StationManager.isPlayerInStation(serverPlayer)) {
            serverPlayer.displayClientMessage(
                    Component.translatable("message.restaurant67.domain.no_domain_in_station"), true);
            return InteractionResultHolder.fail(stack);
        }
        if (DomainLocks.hasAny(serverPlayer.getServer(), serverPlayer.getUUID())) {
            serverPlayer.displayClientMessage(
                    Component.translatable("message.restaurant67.domain.other_active"), true);
            return InteractionResultHolder.fail(stack);
        }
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

    /**
     * 选「可以进入体内」的目标：领域内 + 2 格内 + 站在其背后。
     *
     * <p>背后判定：目标自身朝向与「目标→玩家」水平方向的夹角 > 90°（即玩家在目标身后半球）。
     */
    private static LivingEntity findBackTarget(TyrannyDomainManager domains, ServerPlayer player) {
        ServerLevel level = player.serverLevel();
        double rangeSqr = BACK_RANGE * BACK_RANGE;
        LivingEntity best = null;
        double bestSqr = rangeSqr;
        for (LivingEntity entity : level.getEntitiesOfClass(LivingEntity.class,
                player.getBoundingBox().inflate(BACK_RANGE),
                e -> e != player && e.isAlive() && !e.isSpectator())) {
            double distanceSqr = player.distanceToSqr(entity);
            if (distanceSqr > bestSqr || !domains.isInsideDomain(player, entity)) {
                continue;
            }
            if (!isBehind(player, entity)) {
                continue;
            }
            bestSqr = distanceSqr;
            best = entity;
        }
        return best;
    }

    /** 玩家是否位于目标身后半球（水平分量点积为负）。 */
    private static boolean isBehind(ServerPlayer player, LivingEntity target) {
        Vec3 look = target.getLookAngle();
        Vec3 toPlayer = new Vec3(player.getX() - target.getX(), 0.0D, player.getZ() - target.getZ());
        if (toPlayer.lengthSqr() < 1.0E-4D) {
            return true; // 完全重合，算贴背
        }
        toPlayer = toPlayer.normalize();
        return look.x * toPlayer.x + look.z * toPlayer.z < 0.0D;
    }
}
