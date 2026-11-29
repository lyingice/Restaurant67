package com.restaurant67.forge.station.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.restaurant67.common.R67Constants;
import com.restaurant67.forge.station.FoodPlatformEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;

/**
 * 食物平台渲染器：渲染石板平台模型，并在其上渲染当前展示食物。
 */
public class FoodPlatformRenderer extends EntityRenderer<FoodPlatformEntity> {

    private static final ResourceLocation TEXTURE =
            new ResourceLocation(R67Constants.MOD_ID, "textures/entity/food_platform.png");

    private final FoodPlatformModel<FoodPlatformEntity> model;

    public FoodPlatformRenderer(EntityRendererProvider.Context context) {
        super(context);
        this.model = new FoodPlatformModel<>(context.bakeLayer(FoodPlatformModel.LAYER_LOCATION));
    }

    @Override
    public void render(FoodPlatformEntity entity, float entityYaw, float partialTick, PoseStack poseStack,
                       MultiBufferSource buffer, int packedLight) {
        poseStack.pushPose();
        // 复刻原版实体渲染变换：yaw 旋转 + Y 翻转 + 地面偏移
        poseStack.mulPose(Axis.YP.rotationDegrees(180.0F - entityYaw));
        poseStack.scale(-1.0F, -1.0F, 1.0F);
        poseStack.translate(0.0F, -1.501F, 0.0F);
        VertexConsumer vertexConsumer = buffer.getBuffer(this.model.renderType(getTextureLocation(entity)));
        this.model.renderToBuffer(poseStack, vertexConsumer, packedLight, OverlayTexture.NO_OVERLAY,
                1.0F, 1.0F, 1.0F, 1.0F);
        poseStack.popPose();

        // 平台上的食物（有食物时渲染展示物品）
        ItemStack display = entity.getDisplayFood();
        if (entity.getFoodCount() > 0 && !display.isEmpty()) {
            poseStack.pushPose();
            poseStack.translate(0.0D, 0.4D, 0.0D);
            poseStack.scale(0.6F, 0.6F, 0.6F);
            Minecraft.getInstance().getItemRenderer().renderStatic(display, ItemDisplayContext.GROUND,
                    packedLight, OverlayTexture.NO_OVERLAY, poseStack, buffer, entity.level(), entity.getId());
            poseStack.popPose();
        }
        super.render(entity, entityYaw, partialTick, poseStack, buffer, packedLight);
    }

    @Override
    public ResourceLocation getTextureLocation(FoodPlatformEntity entity) {
        return TEXTURE;
    }
}
