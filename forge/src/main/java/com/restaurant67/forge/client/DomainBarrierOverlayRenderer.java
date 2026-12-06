package com.restaurant67.forge.client;

import com.mojang.blaze3d.vertex.BufferBuilder;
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
 * 结界覆层渲染：在实心方块外层绘制微膨胀的结界贴图立方体，遮蔽原方块视觉。
 *
 * <p>不修改任何方块状态，因此领域溃散后无需还原，画面自然恢复。
 * 只绘制距离内的缓存坐标；位置缓存由 {@link ClientDomainCache} 维护。
 */
@Mod.EventBusSubscriber(modid = R67Constants.MOD_ID, value = Dist.CLIENT)
public final class DomainBarrierOverlayRenderer {

    private static final ResourceLocation BARRIER_TEXTURE = new ResourceLocation(
            R67Constants.MOD_ID, "textures/block/domain_barrier_67.png");

    /** 固体贴图渲染类型：结界要的就是"黑屋子"观感，不透明才有压迫感。 */
    private static final RenderType OVERLAY_TYPE = RenderType.entitySolid(BARRIER_TEXTURE);

    /**
     * 覆层专用的立即模式缓冲。上游字节码确认：Iris/Oculus 会包装游戏共享的 RenderBuffers，
     * 按类型 endBatch 时可能截获共享批次；自持 BufferBuilder 可绕开这条路径。
     * 仅在渲染线程使用，跨帧复用。
     */
    private static final MultiBufferSource.BufferSource OVERLAY_BUFFERS =
            MultiBufferSource.immediate(new BufferBuilder(OVERLAY_TYPE.bufferSize()));

    /** 微膨胀量，避免与原始方块表面 z-fight。 */
    private static final float INFLATE = 0.002F;

    /** 与相机的最小绘制距离（格）：更近的立方体不画，避免面片糊在脸上。 */
    private static final double MIN_RENDER_DISTANCE = 0.3D;

    private DomainBarrierOverlayRenderer() {
    }

    @SubscribeEvent
    public static void onRenderLevelStage(RenderLevelStageEvent event) {
        // 选 AFTER_ENTITIES：原版在实体渲染后、beginTranslucents（透明地形）前触发，
        // 此时世界不透明几何仍参与深度、透明地形尚未渲染并做深度快照，覆层在此立即提交；
        // 该阶段不是 Sodium/Embeddium 模拟的地形 layer 事件。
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

        // 1.20.1 的 RenderLevelStageEvent 没有 getModelViewMatrix()，只能取 event 的 PoseStack。
        // 注意：该 PoseStack 的矩阵不含相机位移（没有预先平移 -cameraPos），
        // 所以顶点必须自行减去 cameraPos 转成相机相对坐标，否则会随相机位置整体偏移。
        PoseStack poseStack = event.getPoseStack();
        Matrix4f matrix = poseStack.last().pose();
        Matrix3f normalMatrix = poseStack.last().normal();

        VertexConsumer consumer = null;

        for (BlockPos pos : positions) {
            double dx = pos.getX() + 0.5D - cameraPos.x;
            double dy = pos.getY() + 0.5D - cameraPos.y;
            double dz = pos.getZ() + 0.5D - cameraPos.z;
            double distSqr = dx * dx + dy * dy + dz * dz;
            if (distSqr > maxDistanceSqr) {
                continue;
            }
            // 贴脸剔除：相机所在格的立方体会占满整个屏幕，直接从视野里去掉
            if (distSqr < MIN_RENDER_DISTANCE * MIN_RENDER_DISTANCE) {
                continue;
            }
            if (consumer == null) {
                consumer = OVERLAY_BUFFERS.getBuffer(OVERLAY_TYPE);
            }
            drawCube(consumer, matrix, normalMatrix, cameraPos, pos);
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

    /** 绘制微膨胀立方体；顶点先转为相机相对坐标，再由事件 PoseStack 的矩阵变换。 */
    private static void drawCube(VertexConsumer consumer, Matrix4f matrix, Matrix3f normalMatrix,
                                 Vec3 cameraPos, BlockPos pos) {
        // 先用 double 减去相机坐标，避免远距离顶点转 float 后丢精度；再叠加原微膨胀量。
        float x0 = (float) (pos.getX() - cameraPos.x) - INFLATE;
        float y0 = (float) (pos.getY() - cameraPos.y) - INFLATE;
        float z0 = (float) (pos.getZ() - cameraPos.z) - INFLATE;
        float x1 = (float) (pos.getX() + 1.0D - cameraPos.x) + INFLATE;
        float y1 = (float) (pos.getY() + 1.0D - cameraPos.y) + INFLATE;
        float z1 = (float) (pos.getZ() + 1.0D - cameraPos.z) + INFLATE;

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