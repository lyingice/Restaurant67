package com.restaurant67.forge.client;

import com.restaurant67.common.R67Constants;
import com.restaurant67.forge.network.SimpleDomainSyncPacket.Ring;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * 简易领域脚底粒子圆环（#4，仅客户端）。
 *
 * <p>每 tick 在同步圆心处沿水平圆环生成白色粒子，半径 = baseRadius * integrity。
 * 只处理当前维度且距离玩家 64 格内的简易领域，避免无谓开销。
 */
@Mod.EventBusSubscriber(modid = R67Constants.MOD_ID, value = Dist.CLIENT)
public final class SimpleDomainParticleRenderer {

    /** 圆环采样点数。 */
    private static final int POINTS = 40;
    /** 粒子最大绘制距离（格）。 */
    private static final double MAX_DISTANCE_SQR = 64.0D * 64.0D;

    private SimpleDomainParticleRenderer() {
    }

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        Minecraft minecraft = Minecraft.getInstance();
        ClientLevel level = minecraft.level;
        if (level == null || minecraft.player == null) {
            return;
        }
        if (ClientSimpleDomainCache.rings().isEmpty()) {
            return;
        }

        String dimension = level.dimension().location().toString();
        Vec3 eyePos = minecraft.player.position();
        for (Ring ring : ClientSimpleDomainCache.rings()) {
            if (!ring.dimension().equals(dimension) || ring.radius() <= 0.0D) {
                continue;
            }
            double dx = ring.cx() - eyePos.x;
            double dy = ring.cy() - eyePos.y;
            double dz = ring.cz() - eyePos.z;
            if (dx * dx + dy * dy + dz * dz > MAX_DISTANCE_SQR) {
                continue;
            }
            // 每 tick 重新铺满一整圈白色粒子
            for (int i = 0; i < POINTS; i++) {
                double angle = Math.PI * 2.0D * i / POINTS;
                double x = ring.cx() + Math.cos(angle) * ring.radius();
                double z = ring.cz() + Math.sin(angle) * ring.radius();
                level.addParticle(ParticleTypes.END_ROD,
                        x, ring.cy() + 0.05D, z, 0.0D, 0.0D, 0.0D);
            }
        }
    }
}
