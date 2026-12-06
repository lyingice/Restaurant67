package com.restaurant67.neoforge.client;

import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.restaurant67.common.R67Constants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

import java.util.Set;

/**
 * 结界覆层渲染：在实心方块外层绘制微膨胀的结界贴图立方体，遮蔽原方块视觉。
 *
 * <p>不修改任何方块状态，因此领域溃散后无需还原，画面自然恢复。
 * 只绘制距离内的缓存坐标；位置缓存由 {@link ClientDomainCache} 维护。
 */
@EventBusSubscriber(modid = R67Constants.MOD_ID, value = Dist.CLIENT)
public final class DomainBarrierOverlayRenderer {

    private static final ResourceLocation BARRIER_TEXTURE = ResourceLocation.fromNamespaceAndPath(
            R67Constants.MOD_ID, "textures/block/domain_barrier_67.png");
    private static final RenderType OVERLAY_TYPE = RenderType.entitySolid(BARRIER_TEXTURE);
    // Iris 的共享实体缓冲不响应按类型提交；覆层用自己的缓冲，才能在当前阶段立即绘制。
    private static final MultiBufferSource.BufferSource OVERLAY_BUFFERS =
            MultiBufferSource.immediate(new ByteBufferBuilder(OVERLAY_TYPE.bufferSize()));

    /** 微膨胀量，避免与原始方块表面 z-fight。 */
    private static final float INFLATE = 0.002F;

    /** 与相机的最小绘制距离（格）：更近的立方体不画，避免面片糊在脸上。 */
    private static final double MIN_RENDER_DISTANCE = 0.3D;

    private DomainBarrierOverlayRenderer() {
    }

    @SubscribeEvent
    public static void onRenderLevelStage(RenderLevelStageEvent event) {
        // 在半透明地形绘制和光影深度快照之前提交不透明覆层。
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_ENTITIES) {
            return;
        }
        Minecraft minecraft = Minecraft.getInstance();
        ClientLevel level = minecraft.level;
        if (level == null) {
            return;
        }

        Vec3 cameraPos = event.getCamera().getPosition();
        ClientDomainCache.ensureFresh(level, cameraPos);
        Set<BlockPos> positions = ClientDomainCache.exposedPositions();
        if (positions.isEmpty()) {
            return;
        }

        double maxDistance = minecraft.options.getEffectiveRenderDistance() * 16.0D;
        double maxDistanceSqr = maxDistance * maxDistance;
        VertexConsumer consumer = null;

        for (BlockPos pos : positions) {
            double dx = pos.getX() + 0.5D - cameraPos.x;
            double dy = pos.getY() + 0.5D - cameraPos.y;
            double dz = pos.getZ() + 0.5D - cameraPos.z;
            double distSqr = dx * dx + dy * dy + dz * dz;
            if (distSqr > maxDistanceSqr) {
                continue;
            }
            // 贴脸剔除：相机所在格的立方体会占满整个屏幕
            if (distSqr < MIN_RENDER_DISTANCE * MIN_RENDER_DISTANCE) {
                continue;
            }
            if (consumer == null) {
                consumer = OVERLAY_BUFFERS.getBuffer(OVERLAY_TYPE);
            }
            drawCube(consumer, pos, cameraPos);
        }

        if (consumer != null) {
            OVERLAY_BUFFERS.endBatch(OVERLAY_TYPE);
        }
    }

    /** 断开连接时清空客户端缓存，避免跨世界残留。 */
    @SubscribeEvent
    public static void onLoggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
        ClientDomainCache.clear();
        ClientSimpleDomainCache.clear();
    }

    private static void drawCube(VertexConsumer consumer, BlockPos pos, Vec3 cameraPos) {
        // AFTER_ENTITIES 已把相机旋转设进全局视图矩阵。顶点只减相机位置，不能再乘事件矩阵。
        float x0 = (float) (pos.getX() - cameraPos.x) - INFLATE;
        float y0 = (float) (pos.getY() - cameraPos.y) - INFLATE;
        float z0 = (float) (pos.getZ() - cameraPos.z) - INFLATE;
        float x1 = (float) (pos.getX() + 1.0D - cameraPos.x) + INFLATE;
        float y1 = (float) (pos.getY() + 1.0D - cameraPos.y) + INFLATE;
        float z1 = (float) (pos.getZ() + 1.0D - cameraPos.z) + INFLATE;

        // 北面 -Z
        addQuad(consumer, x1, y0, z0, x0, y0, z0, x0, y1, z0, x1, y1, z0, 0.0F, 0.0F, -1.0F);
        // 南面 +Z
        addQuad(consumer, x0, y0, z1, x1, y0, z1, x1, y1, z1, x0, y1, z1, 0.0F, 0.0F, 1.0F);
        // 西面 -X
        addQuad(consumer, x0, y0, z0, x0, y0, z1, x0, y1, z1, x0, y1, z0, -1.0F, 0.0F, 0.0F);
        // 东面 +X
        addQuad(consumer, x1, y0, z1, x1, y0, z0, x1, y1, z0, x1, y1, z1, 1.0F, 0.0F, 0.0F);
        // 底面 -Y
        addQuad(consumer, x1, y0, z1, x0, y0, z1, x0, y0, z0, x1, y0, z0, 0.0F, -1.0F, 0.0F);
        // 顶面 +Y
        addQuad(consumer, x0, y1, z1, x1, y1, z1, x1, y1, z0, x0, y1, z0, 0.0F, 1.0F, 0.0F);
    }

    /** 按“左下、右下、右上、左上”的顺序写入一个四边形。 */
    private static void addQuad(VertexConsumer consumer,
                                float x1, float y1, float z1,
                                float x2, float y2, float z2,
                                float x3, float y3, float z3,
                                float x4, float y4, float z4,
                                float nx, float ny, float nz) {
        addVertex(consumer, x1, y1, z1, 0.0F, 1.0F, nx, ny, nz);
        addVertex(consumer, x2, y2, z2, 1.0F, 1.0F, nx, ny, nz);
        addVertex(consumer, x3, y3, z3, 1.0F, 0.0F, nx, ny, nz);
        addVertex(consumer, x4, y4, z4, 0.0F, 0.0F, nx, ny, nz);
    }

    private static void addVertex(VertexConsumer consumer, float x, float y, float z, float u, float v,
                                  float nx, float ny, float nz) {
        consumer.addVertex(x, y, z)
                .setColor(255, 255, 255, 255)
                .setUv(u, v)
                .setOverlay(OverlayTexture.NO_OVERLAY)
                .setLight(LightTexture.FULL_BRIGHT)
                .setNormal(nx, ny, nz);
    }
}