package com.restaurant67.neoforge.toilet.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.restaurant67.common.R67Constants;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;

/**
 * toilet 模块通用占位渲染器：按模型层 + 贴图渲染单个部件，复刻原版实体渲染变换。
 */
public class ToiletEntityRenderer<T extends Entity> extends EntityRenderer<T> {

    private final ResourceLocation texture;
    private final ToiletBoxModel<T> model;

    public ToiletEntityRenderer(EntityRendererProvider.Context context,
                                ModelLayerLocation layer, ResourceLocation texture) {
        super(context);
        this.texture = texture;
        this.model = new ToiletBoxModel<>(context.bakeLayer(layer));
        this.shadowRadius = 0.4F;
    }

    /** 实体贴图路径工厂：textures/entity/<name>.png。 */
    public static ResourceLocation entityTexture(String name) {
        return ResourceLocation.fromNamespaceAndPath(R67Constants.MOD_ID, "textures/entity/" + name + ".png");
    }

    @Override
    public void render(T entity, float entityYaw, float partialTick, PoseStack poseStack,
                       MultiBufferSource buffer, int packedLight) {
        poseStack.pushPose();
        // 原版实体渲染变换：yaw 旋转 + Y 翻转 + 地面偏移
        poseStack.mulPose(Axis.YP.rotationDegrees(180.0F - entityYaw));
        poseStack.scale(-1.0F, -1.0F, 1.0F);
        poseStack.translate(0.0F, -1.501F, 0.0F);
        VertexConsumer vertexConsumer = buffer.getBuffer(this.model.renderType(this.texture));
        this.model.renderToBuffer(poseStack, vertexConsumer, packedLight, OverlayTexture.NO_OVERLAY,
                1.0F, 1.0F, 1.0F, 1.0F);
        poseStack.popPose();
        super.render(entity, entityYaw, partialTick, poseStack, buffer, packedLight);
    }

    @Override
    public ResourceLocation getTextureLocation(T entity) {
        return this.texture;
    }
}
