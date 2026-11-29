package com.restaurant67.forge.client;

import com.restaurant67.common.R67Constants;
import com.restaurant67.forge.SimpleDomainManager;
import com.restaurant67.forge.network.SimpleDomainSyncPacket.Ring;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Vector3f;

/**
 * 简易领域脚底粒子圆环（#4，仅客户端）。
 *
 * <p>复刻 purgatory-domain 的展现效果：脚下一圈彩色尘埃粒子环，
 * 颜色随完整度白→金→红→黑分段变化，半径随完整度收缩，转速随完整度下降加快。
 * 只处理当前维度且距离玩家 64 格内的简易领域，避免无谓开销。
 */
@Mod.EventBusSubscriber(modid = R67Constants.MOD_ID, value = Dist.CLIENT)
public final class SimpleDomainParticleRenderer {

    /** 圆环采样点数（与 purgatory-domain 一致）。 */
    private static final int POINTS = 28;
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
        long gameTime = level.getGameTime();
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
            // 由同步半径反推完整度（radius = baseRadius * integrity）
            float integrity = (float) Math.min(1.0D,
                    Math.max(0.0D, ring.radius() / SimpleDomainManager.BASE_RADIUS));
            // 半径曲线复刻 purgatory：1 + (maxRadius - 1) * progress
            double radius = 1.0D + (SimpleDomainManager.BASE_RADIUS - 1.0D) * integrity;
            DustParticleOptions dust = new DustParticleOptions(colorFor(integrity), 1.0F);
            // 转速随完整度下降加快
            double speed = 0.03D + (1.0D - integrity) * 0.22D;
            double offset = gameTime * speed;
            for (int i = 0; i < POINTS; i++) {
                double angle = offset + Math.PI * 2.0D * i / POINTS;
                double x = ring.cx() + Math.cos(angle) * radius;
                double z = ring.cz() + Math.sin(angle) * radius;
                level.addParticle(dust, x, ring.cy() + 0.05D, z, 0.0D, 0.0D, 0.0D);
            }
        }
    }

    /** 颜色分段（复刻 purgatory-domain.colorFor）：白→金→红→黑。 */
    private static Vector3f colorFor(float progress) {
        if (progress > 0.75F) {
            return new Vector3f(1.0F, 1.0F, 1.0F);
        }
        if (progress > 0.5F) {
            return new Vector3f(1.0F, 0.85F, 0.15F);
        }
        if (progress > 0.25F) {
            return new Vector3f(1.0F, 0.12F, 0.08F);
        }
        return new Vector3f(0.05F, 0.05F, 0.05F);
    }
}
