package com.restaurant67.neoforge.station.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.restaurant67.common.R67Constants;
import com.restaurant67.neoforge.station.StationStrawberryTowerEntity;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;

/**
 * 站台版草莓塔渲染器：红棕色旋涡塔，整体缓慢自转。
 */
public class StationStrawberryTowerRenderer extends EntityRenderer<StationStrawberryTowerEntity> {

    private static final ResourceLocation TEXTURE =
            ResourceLocation.fromNamespaceAndPath(R67Constants.MOD_ID, "textures/entity/strawberry_tower.png");
    /** 每 tick 自转角度（度）。 */
    private static final float SPIN_PER_TICK = 2.0F;

    private final StationStrawberryTowerModel<StationStrawberryTowerEntity> model;

    public StationStrawberryTowerRenderer(EntityRendererProvider.Context context) {
        super(context);
        this.model = new StationStrawberryTowerModel<>(
                context.bakeLayer(StationStrawberryTowerModel.LAYER_LOCATION));
        this.shadowRadius = 0.3F;
    }

    @Override
    public void render(StationStrawberryTowerEntity entity, float entityYaw, float partialTick,
                       PoseStack poseStack, MultiBufferSource buffer, int packedLight) {
        poseStack.pushPose();
        poseStack.mulPose(Axis.YP.rotationDegrees(180.0F - entityYaw));
        poseStack.mulPose(Axis.YP.rotationDegrees((entity.tickCount + partialTick) * SPIN_PER_TICK));
        poseStack.scale(-1.0F, -1.0F, 1.0F);
        poseStack.translate(0.0F, -1.501F, 0.0F);
        VertexConsumer vertexConsumer = buffer.getBuffer(this.model.renderType(getTextureLocation(entity)));
        this.model.renderToBuffer(poseStack, vertexConsumer, packedLight, OverlayTexture.NO_OVERLAY,
                1.0F, 1.0F, 1.0F, 1.0F);
        poseStack.popPose();
        super.render(entity, entityYaw, partialTick, poseStack, buffer, packedLight);
    }

    @Override
    public ResourceLocation getTextureLocation(StationStrawberryTowerEntity entity) {
        return TEXTURE;
    }
}
