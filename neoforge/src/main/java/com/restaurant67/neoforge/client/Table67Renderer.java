package com.restaurant67.neoforge.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.restaurant67.client.Table67Model;
import com.restaurant67.common.R67Constants;
import com.restaurant67.neoforge.Table67Entity;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;

/**
 * 67餐桌渲染器：按实体的 SCALE 同步值整体缩放后渲染共享模型。
 */
public class Table67Renderer extends EntityRenderer<Table67Entity> {

    private static final ResourceLocation TEXTURE =
            ResourceLocation.fromNamespaceAndPath(R67Constants.MOD_ID, "textures/entity/table_67.png");

    private final Table67Model<Table67Entity> model;

    public Table67Renderer(EntityRendererProvider.Context context) {
        super(context);
        this.model = new Table67Model<>(context.bakeLayer(Table67Model.LAYER_LOCATION));
    }

    @Override
    public void render(Table67Entity entity, float entityYaw, float partialTick, PoseStack poseStack,
                       MultiBufferSource buffer, int packedLight) {
        float scale = entity.getTableScale();
        poseStack.pushPose();
        // 复刻原版实体渲染变换：yaw 旋转 + Y 翻转（Blockbench 模型 upright 的关键）+ 地面偏移
        poseStack.mulPose(Axis.YP.rotationDegrees(180.0F - entityYaw));
        poseStack.scale(-scale, -scale, scale);
        poseStack.translate(0.0F, -1.501F, 0.0F);
        VertexConsumer vertexConsumer = buffer.getBuffer(this.model.renderType(getTextureLocation(entity)));
        // 共享模型同时声明了 1.20.1 浮点颜色与 1.21.1 整数颜色重载，这里沿用浮点重载即可
        this.model.renderToBuffer(poseStack, vertexConsumer, packedLight, OverlayTexture.NO_OVERLAY,
                1.0F, 1.0F, 1.0F, 1.0F);
        poseStack.popPose();
    }

    @Override
    public ResourceLocation getTextureLocation(Table67Entity entity) {
        return TEXTURE;
    }
}
