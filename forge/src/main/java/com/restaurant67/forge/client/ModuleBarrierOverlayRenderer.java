package com.restaurant67.forge.client;

import com.mojang.blaze3d.vertex.PoseStack;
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
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix3f;
import org.joml.Matrix4f;

import java.util.Set;

/**
 * 模块内部结界覆层渲染：在模块封闭球内的实心方块外层绘制微膨胀不透明黑立方体，
 * 用结界贴图遮蔽原方块视觉（参考主领域 {@link DomainBarrierOverlayRenderer}）。
 *
 * <p>不修改任何方块状态，因此球溃散后无需还原，画面自然恢复。
 * 只绘制附近且在视锥内的缓存坐标；位置缓存由 {@link ClientModuleBarrierCache} 维护。
 */
@Mod.EventBusSubscriber(modid = R67Constants.MOD_ID, value = Dist.CLIENT)
public final class ModuleBarrierOverlayRenderer {

    private static final ResourceLocation BARRIER_TEXTURE = new ResourceLocation(
            R67Constants.MOD_ID, "textures/block/domain_barrier_67.png");

    /** 不透明方块贴图渲染类型。 */
    private static final RenderType OVERLAY_TYPE = RenderType.entitySolid(BARRIER_TEXTURE);

    /** 微膨胀量，避免与原始方块表面 z-fight（略大于主领域，避免重叠时抖动）。 */
    private static final float INFLATE = 0.003F;

    private ModuleBarrierOverlayRenderer() {
    }

    @SubscribeEvent
    public static void onRenderLevelStage(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_SOLID_BLOCKS) {
            return;
        }
        Minecraft minecraft = Minecraft.getInstance();
        ClientLevel level = minecraft.level;
        if (level == null) {
            return;
        }

        Vec3 cameraPos = event.getCamera().getPosition();
        ClientModuleBarrierCache.ensureFresh(level, cameraPos);
        Set<BlockPos> positions = ClientModuleBarrierCache.exposedPositions();
        if (positions.isEmpty()) {
            return;
        }

        double maxDistance = minecraft.options.getEffectiveRenderDistance() * 16.0D;
        double maxDistanceSqr = maxDistance * maxDistance;

        PoseStack poseStack = event.getPoseStack();
        poseStack.pushPose();
        // 事件模型视图矩阵只含相机旋转：清零平移后按相机相对坐标绘制
        poseStack.translate(-cameraPos.x, -cameraPos.y, -cameraPos.z);
        Matrix4f matrix = poseStack.last().pose();
        Matrix3f normalMatrix = poseStack.last().normal();

        MultiBufferSource.BufferSource buffers = minecraft.renderBuffers().bufferSource();
        VertexConsumer consumer = buffers.getBuffer(OVERLAY_TYPE);
        boolean rendered = false;

        for (BlockPos pos : positions) {
            double dx = pos.getX() + 0.5D - cameraPos.x;
            double dy = pos.getY() + 0.5D - cameraPos.y;
            double dz = pos.getZ() + 0.5D - cameraPos.z;
            if (dx * dx + dy * dy + dz * dz > maxDistanceSqr) {
                continue;
            }
            AABB box = new AABB(
                    pos.getX() - INFLATE, pos.getY() - INFLATE, pos.getZ() - INFLATE,
                    pos.getX() + 1.0D + INFLATE, pos.getY() + 1.0D + INFLATE, pos.getZ() + 1.0D + INFLATE);
            if (!event.getFrustum().isVisible(box)) {
                continue;
            }
            drawCube(consumer, matrix, normalMatrix, pos);
            rendered = true;
        }

        if (rendered) {
            buffers.endBatch(OVERLAY_TYPE);
        }
        poseStack.popPose();
    }

    /** 断开连接时清空客户端缓存，避免跨世界残留。 */
    @SubscribeEvent
    public static void onLoggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
        ClientModuleBarrierCache.clear();
    }

    /** 绘制微膨胀立方体；六个面均为外向法线，贴合实心方块外观。 */
    private static void drawCube(VertexConsumer consumer, Matrix4f matrix, Matrix3f normalMatrix, BlockPos pos) {
        float x0 = pos.getX() - INFLATE;
        float y0 = pos.getY() - INFLATE;
        float z0 = pos.getZ() - INFLATE;
        float x1 = pos.getX() + 1.0F + INFLATE;
        float y1 = pos.getY() + 1.0F + INFLATE;
        float z1 = pos.getZ() + 1.0F + INFLATE;

        // 北面 -Z
        addQuad(consumer, matrix, normalMatrix,
                x1, y0, z0, x0, y0, z0, x0, y1, z0, x1, y1, z0, 0.0F, 0.0F, -1.0F);
        // 南面 +Z
        addQuad(consumer, matrix, normalMatrix,
                x0, y0, z1, x1, y0, z1, x1, y1, z1, x0, y1, z1, 0.0F, 0.0F, 1.0F);
        // 西面 -X
        addQuad(consumer, matrix, normalMatrix,
                x0, y0, z0, x0, y0, z1, x0, y1, z1, x0, y1, z0, -1.0F, 0.0F, 0.0F);
        // 东面 +X
        addQuad(consumer, matrix, normalMatrix,
                x1, y0, z1, x1, y0, z0, x1, y1, z0, x1, y1, z1, 1.0F, 0.0F, 0.0F);
        // 底面 -Y
        addQuad(consumer, matrix, normalMatrix,
                x1, y0, z1, x0, y0, z1, x0, y0, z0, x1, y0, z0, 0.0F, -1.0F, 0.0F);
        // 顶面 +Y
        addQuad(consumer, matrix, normalMatrix,
                x0, y1, z1, x1, y1, z1, x1, y1, z0, x0, y1, z0, 0.0F, 1.0F, 0.0F);
    }

    /** 按“左下、右下、右上、左上”的顺序写入一个四边形。 */
    private static void addQuad(VertexConsumer consumer, Matrix4f matrix, Matrix3f normalMatrix,
                                float x1, float y1, float z1,
                                float x2, float y2, float z2,
                                float x3, float y3, float z3,
                                float x4, float y4, float z4,
                                float nx, float ny, float nz) {
        addVertex(consumer, matrix, normalMatrix, x1, y1, z1, 0.0F, 1.0F, nx, ny, nz);
        addVertex(consumer, matrix, normalMatrix, x2, y2, z2, 1.0F, 1.0F, nx, ny, nz);
        addVertex(consumer, matrix, normalMatrix, x3, y3, z3, 1.0F, 0.0F, nx, ny, nz);
        addVertex(consumer, matrix, normalMatrix, x4, y4, z4, 0.0F, 0.0F, nx, ny, nz);
    }

    private static void addVertex(VertexConsumer consumer, Matrix4f matrix, Matrix3f normalMatrix,
                                  float x, float y, float z, float u, float v,
                                  float nx, float ny, float nz) {
        consumer.vertex(matrix, x, y, z)
                .color(255, 255, 255, 255)
                .uv(u, v)
                .overlayCoords(OverlayTexture.NO_OVERLAY)
                // 结界自身发光，使用全亮光照避免洞穴内变暗
                .uv2(LightTexture.FULL_BRIGHT)
                .normal(normalMatrix, nx, ny, nz)
                .endVertex();
    }
}
