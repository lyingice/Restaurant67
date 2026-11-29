package com.restaurant67.neoforge.station.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.restaurant67.common.R67Constants;
import com.restaurant67.neoforge.station.StationGoldenPythonEntity;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;

/**
 * 站台版黄金巨蟒渲染器（复用共享贴图 textures/entity/golden_python.png，只新增代码不新增贴图）。
 */
public class StationGoldenPythonRenderer extends EntityRenderer<StationGoldenPythonEntity> {

    private static final ResourceLocation TEXTURE =
            ResourceLocation.fromNamespaceAndPath(R67Constants.MOD_ID, "textures/entity/golden_python.png");

    private final StationGoldenPythonModel<StationGoldenPythonEntity> model;

    public StationGoldenPythonRenderer(EntityRendererProvider.Context context) {
        super(context);
        this.model = new StationGoldenPythonModel<>(context.bakeLayer(StationGoldenPythonModel.LAYER_LOCATION));
        this.shadowRadius = 0.35F;
    }

    @Override
    public void render(StationGoldenPythonEntity entity, float entityYaw, float partialTick, PoseStack poseStack,
                       MultiBufferSource buffer, int packedLight) {
        poseStack.pushPose();
        poseStack.mulPose(Axis.YP.rotationDegrees(180.0F - entityYaw));
        poseStack.scale(-1.0F, -1.0F, 1.0F);
        poseStack.translate(0.0F, -1.501F, 0.0F);
        VertexConsumer vertexConsumer = buffer.getBuffer(this.model.renderType(getTextureLocation(entity)));
        this.model.renderToBuffer(poseStack, vertexConsumer, packedLight, OverlayTexture.NO_OVERLAY,
                1.0F, 1.0F, 1.0F, 1.0F);
        poseStack.popPose();
        super.render(entity, entityYaw, partialTick, poseStack, buffer, packedLight);
    }

    @Override
    public ResourceLocation getTextureLocation(StationGoldenPythonEntity entity) {
        return TEXTURE;
    }
}
