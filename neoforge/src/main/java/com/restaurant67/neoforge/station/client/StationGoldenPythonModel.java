package com.restaurant67.neoforge.station.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.restaurant67.common.R67Constants;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;

/**
 * 站台版黄金巨蟒占位模型：四层渐缩盘绕 + 两只眼睛，约占 1×0.75 格。
 *
 * <p>造型概念沿用 toilet 模块的「黄金巨蟒（其实是大便）」，但本类在 station 子包内独立实现。
 */
public class StationGoldenPythonModel<T extends Entity> extends EntityModel<T> {

    public static final ModelLayerLocation LAYER_LOCATION =
            new ModelLayerLocation(ResourceLocation.fromNamespaceAndPath(R67Constants.MOD_ID, "station_golden_python"), "main");

    private final ModelPart body;

    public StationGoldenPythonModel(ModelPart root) {
        this.body = root.getChild("body");
    }

    /** 四层渐缩盘绕 + 尖顶 + 两只眼睛。 */
    public static LayerDefinition createBodyLayer() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();
        root.addOrReplaceChild("body", CubeListBuilder.create()
                        .texOffs(0, 0).addBox(-8.0F, -4.0F, -8.0F, 16.0F, 4.0F, 16.0F)
                        .texOffs(0, 20).addBox(-6.0F, -8.0F, -6.0F, 12.0F, 4.0F, 12.0F)
                        .texOffs(0, 36).addBox(-4.0F, -11.0F, -4.0F, 8.0F, 3.0F, 8.0F)
                        .texOffs(32, 36).addBox(-2.0F, -13.0F, -2.0F, 4.0F, 2.0F, 4.0F)
                        .texOffs(48, 36).addBox(-5.0F, -7.0F, -7.0F, 2.0F, 2.0F, 1.0F)
                        .texOffs(48, 40).addBox(3.0F, -7.0F, -7.0F, 2.0F, 2.0F, 1.0F),
                PartPose.offset(0.0F, 24.0F, 0.0F));
        return LayerDefinition.create(mesh, 64, 64);
    }

    @Override
    public void setupAnim(T entity, float limbSwing, float limbSwingAmount, float ageInTicks,
                          float netHeadYaw, float headPitch) {
        // 占位模型无动画
    }

    // 1.20.1 浮点颜色签名（不加 @Override，内部走 ModelPart 4 参 render）
    public void renderToBuffer(PoseStack poseStack, VertexConsumer vertexConsumer, int packedLight,
                               int packedOverlay, float red, float green, float blue, float alpha) {
        this.body.render(poseStack, vertexConsumer, packedLight, packedOverlay);
    }

    // 1.21.1 打包整数颜色签名（同样不加 @Override，按当前版本生效）
    public void renderToBuffer(PoseStack poseStack, VertexConsumer vertexConsumer, int packedLight,
                               int packedOverlay, int color) {
        this.body.render(poseStack, vertexConsumer, packedLight, packedOverlay);
    }
}
