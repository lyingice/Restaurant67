package com.restaurant67.neoforge.sorcery.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.restaurant67.common.R67Constants;
import com.restaurant67.neoforge.sorcery.SorceryPortalEntity;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * 传送门渲染器：把实体画成一面「立起来的圆形橙色传送门」。
 *
 * <p>做法：一张圆形橙色旋涡贴图（含深色金属门框边环，四角透明）
 * 铺在公告板四边形上——四边形始终正对相机，因此从任意角度都是一面立着的圆门。
 * 分三层叠加：外圈淡光晕 / 门面本体 / 中心高亮核，三层以不同速度、不同方向绕自身法线旋转，
 * 视觉上就是一团在流动的橙色旋涡。顶点一律用 {@link LightTexture#FULL_BRIGHT} 全亮，
 * 洞穴/夜里也能看清。
 *
 * <p>实体的时间线（存在 5 秒、触碰传送、冷却 60 秒）完全在服务端，本渲染器只读
 * {@code tickCount} 做淡入淡出与旋转动画，不改任何逻辑。
 */
public class SorceryPortalRenderer extends EntityRenderer<SorceryPortalEntity> {

    /** 圆形门面贴图（tools/gen_sorcery_portal.py 程序化生成，128×128 RGBA）。 */
    private static final ResourceLocation PORTAL_TEXTURE = ResourceLocation.fromNamespaceAndPath(
            R67Constants.MOD_ID, "textures/entity/sorcery_portal.png");

    /** 半透明渲染类型：贴图四角透明，圆形轮廓由贴图本身给出。 */
    private static final RenderType PORTAL_TYPE = RenderType.entityTranslucent(PORTAL_TEXTURE);

    /** 门面半径（格）：直径 1.9，正好立在实体 1×2 的占位空间里。 */
    private static final float RADIUS = 0.95F;

    /** 门心高度：实体原点在脚底，圆心抬到 1.0 处。 */
    private static final float CENTER_Y = 1.0F;

    /** 淡入时长（tick）。 */
    private static final float FADE_IN_TICKS = 6.0F;

    /** 淡出时长（tick），与实体 100 tick 生命周期对齐。 */
    private static final float FADE_OUT_TICKS = 14.0F;

    public SorceryPortalRenderer(EntityRendererProvider.Context context) {
        super(context);
        // 纯能量面，不投影
        this.shadowRadius = 0.0F;
    }

    @Override
    public void render(SorceryPortalEntity entity, float entityYaw, float partialTick, PoseStack poseStack,
                       MultiBufferSource buffer, int packedLight) {
        float age = entity.tickCount + partialTick;
        float alpha = fadeAlpha(age);
        if (alpha <= 0.01F) {
            return;
        }
        // 呼吸：半径随时间轻微起伏，让门看起来有脉搏
        float pulse = 1.0F + 0.035F * (float) Math.sin((double) age * 0.25D);

        Camera camera = Minecraft.getInstance().gameRenderer.getMainCamera();

        poseStack.pushPose();
        poseStack.translate(0.0D, CENTER_Y, 0.0D);
        // 公告板：与 GameRenderer 的视图旋转互逆（先偏航、后俯仰的逆序），让门面始终正对相机
        poseStack.mulPose(Axis.YP.rotationDegrees(-(camera.getYRot() + 180.0F)));
        poseStack.mulPose(Axis.XP.rotationDegrees(-camera.getXRot()));

        VertexConsumer consumer = buffer.getBuffer(PORTAL_TYPE);
        Matrix4f matrix = poseStack.last().pose();
        Matrix3f normalMatrix = poseStack.last().normal();

        // 第 1 层：外圈能量光晕（比门面大一成、极淡、反向慢转）
        drawDisc(consumer, matrix, normalMatrix, RADIUS * 1.10F * pulse, 0.5F, 0.5F,
                -age * 1.4F, 255, 186, 96, (int) (alpha * 0.30F * 255.0F));
        // 第 2 层：门面本体（整张贴图：旋涡 + 门框边环），顺时针缓慢旋转
        drawDisc(consumer, matrix, normalMatrix, RADIUS * pulse, 0.5F, 0.5F,
                age * 2.6F, 255, 255, 255, (int) (alpha * 0.94F * 255.0F));
        // 第 3 层：中心高亮核（只取贴图中心 40% 区域），逆时针快转，看起来在翻涌
        drawDisc(consumer, matrix, normalMatrix, RADIUS * 0.52F * pulse, 0.5F, 0.20F,
                -age * 5.4F, 255, 214, 150, (int) (alpha * 0.55F * 255.0F));

        poseStack.popPose();

        super.render(entity, entityYaw, partialTick, poseStack, buffer, packedLight);
    }

    /** 门面是直径 1.9 的公告板，比 1×2 包围盒更宽：关掉视锥裁剪，避免贴边时整面门闪现消失。 */
    @Override
    public boolean shouldRender(SorceryPortalEntity entity, Frustum frustum, double camX, double camY, double camZ) {
        return true;
    }

    @Override
    public ResourceLocation getTextureLocation(SorceryPortalEntity entity) {
        return PORTAL_TEXTURE;
    }

    /** 淡入 / 淡出系数（0..1）：开场 6 tick 渐显，最后 14 tick 渐隐。 */
    private static float fadeAlpha(float age) {
        float alpha = 1.0F;
        if (age < FADE_IN_TICKS) {
            alpha = age / FADE_IN_TICKS;
        }
        float remain = (float) SorceryPortalEntity.LIFETIME_TICKS - age;
        if (remain < FADE_OUT_TICKS) {
            alpha = Math.min(alpha, remain / FADE_OUT_TICKS);
        }
        return Math.max(0.0F, Math.min(1.0F, alpha));
    }

    /**
     * 画一个正方形公告板四边形，贴图整体按 {@code spinDeg} 绕面内法线旋转。
     *
     * <p>贴图是「方形画布 + 内切圆」，旋转的是几何体（等价于旋转贴图），
     * 所以圆轮廓绕中心旋转后仍是同一个圆，四角又始终采到透明像素，不会出现 UV 采样越界。
     *
     * @param uvCenter 贴图采样中心（0..1）
     * @param uvHalf   采样半宽（0.5 = 整张贴图；0.2 = 只取中心 40%）
     */
    private static void drawDisc(VertexConsumer consumer, Matrix4f matrix, Matrix3f normalMatrix,
                                 float radius, float uvCenter, float uvHalf, float spinDeg,
                                 int red, int green, int blue, int alpha) {
        if (alpha <= 0) {
            return;
        }
        double radians = Math.toRadians(spinDeg % 360.0F);
        float cos = (float) Math.cos(radians);
        float sin = (float) Math.sin(radians);
        float u0 = uvCenter - uvHalf;
        float u1 = uvCenter + uvHalf;
        float v0 = uvCenter - uvHalf;
        float v1 = uvCenter + uvHalf;

        // 左下
        addVertex(consumer, matrix, normalMatrix,
                rotationX(-radius, -radius, cos, sin), rotationY(-radius, -radius, cos, sin), 0.0F,
                u0, v1, red, green, blue, alpha);
        // 右下
        addVertex(consumer, matrix, normalMatrix,
                rotationX(radius, -radius, cos, sin), rotationY(radius, -radius, cos, sin), 0.0F,
                u1, v1, red, green, blue, alpha);
        // 右上
        addVertex(consumer, matrix, normalMatrix,
                rotationX(radius, radius, cos, sin), rotationY(radius, radius, cos, sin), 0.0F,
                u1, v0, red, green, blue, alpha);
        // 左上
        addVertex(consumer, matrix, normalMatrix,
                rotationX(-radius, radius, cos, sin), rotationY(-radius, radius, cos, sin), 0.0F,
                u0, v0, red, green, blue, alpha);
    }

    /** 面内旋转后的 x 分量（绕局部 +Z 轴）。 */
    private static float rotationX(float x, float y, float cos, float sin) {
        return x * cos - y * sin;
    }

    /** 面内旋转后的 y 分量（绕局部 +Z 轴）。 */
    private static float rotationY(float x, float y, float cos, float sin) {
        return x * sin + y * cos;
    }

    private static void addVertex(VertexConsumer consumer, Matrix4f matrix, Matrix3f normalMatrix,
                                  float x, float y, float z, float u, float v,
                                  int red, int green, int blue, int alpha) {
        // 1.21.1 移除了 endVertex，法线需自行乘上姿态法线矩阵
        Vector3f normal = normalMatrix.transform(new Vector3f(0.0F, 0.0F, 1.0F));
        consumer.addVertex(matrix, x, y, z)
                .setColor(red, green, blue, alpha)
                .setUv(u, v)
                .setOverlay(OverlayTexture.NO_OVERLAY)
                // 传送门自身发光：用全亮光照，夜里/洞穴里也看得清橙色
                .setLight(LightTexture.FULL_BRIGHT)
                .setNormal(normal.x(), normal.y(), normal.z());
    }
}
