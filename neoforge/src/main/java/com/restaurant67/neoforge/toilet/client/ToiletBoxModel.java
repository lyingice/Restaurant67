package com.restaurant67.neoforge.toilet.client;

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
 * toilet 模块占位模型：公厕（白色马桶）、黄金巨蟒（金棕色盘绕大便）、围观群众（人形）。
 * 造型后续美化；当前保证可见、比例正确。
 *
 * <p>双版本兼容：同时声明 1.20.1 浮点颜色与 1.21.1 整数颜色 renderToBuffer（均不加 @Override），
 * 内部统一走 ModelPart 的 4 参 render（两版本均存在）。
 */
public class ToiletBoxModel<T extends Entity> extends EntityModel<T> {

    public static final ModelLayerLocation TOILET_LAYER =
            new ModelLayerLocation(ResourceLocation.fromNamespaceAndPath(R67Constants.MOD_ID, "public_toilet"), "main");
    public static final ModelLayerLocation PYTHON_LAYER =
            new ModelLayerLocation(ResourceLocation.fromNamespaceAndPath(R67Constants.MOD_ID, "golden_python"), "main");
    public static final ModelLayerLocation SPECTATOR_LAYER =
            new ModelLayerLocation(ResourceLocation.fromNamespaceAndPath(R67Constants.MOD_ID, "spectator_mob"), "main");

    private final ModelPart body;

    public ToiletBoxModel(ModelPart root) {
        this.body = root.getChild("body");
    }

    /** 公厕：底座 + 马桶桶身 + 水箱，总高约 1 格。 */
    public static LayerDefinition createToiletLayer() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();
        root.addOrReplaceChild("body", CubeListBuilder.create()
                .texOffs(0, 0).addBox(-3.0F, -5.0F, -3.0F, 6.0F, 5.0F, 6.0F)
                .texOffs(0, 16).addBox(-5.0F, -9.0F, -5.0F, 10.0F, 4.0F, 10.0F)
                .texOffs(0, 32).addBox(-4.0F, -16.0F, 4.0F, 8.0F, 11.0F, 3.0F),
                PartPose.offset(0.0F, 24.0F, 0.0F));
        return LayerDefinition.create(mesh, 64, 64);
    }

    /** 黄金巨蟒（大便）：四层渐缩盘绕 + 尖顶 + 两只眼睛。 */
    public static LayerDefinition createPythonLayer() {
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

    /** 围观群众：头 + 躯干 + 双臂 + 双腿的简笔人形，约 1.9 格高。 */
    public static LayerDefinition createSpectatorLayer() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();
        root.addOrReplaceChild("body", CubeListBuilder.create()
                .texOffs(0, 0).addBox(-4.0F, -30.0F, -4.0F, 8.0F, 8.0F, 8.0F)
                .texOffs(0, 16).addBox(-4.0F, -22.0F, -2.0F, 8.0F, 12.0F, 4.0F)
                .texOffs(24, 16).addBox(-6.0F, -22.0F, -2.0F, 2.0F, 12.0F, 4.0F)
                .texOffs(36, 16).addBox(4.0F, -22.0F, -2.0F, 2.0F, 12.0F, 4.0F)
                .texOffs(0, 32).addBox(-4.0F, -10.0F, -2.0F, 4.0F, 10.0F, 4.0F)
                .texOffs(16, 32).addBox(0.0F, -10.0F, -2.0F, 4.0F, 10.0F, 4.0F),
                PartPose.offset(0.0F, 24.0F, 0.0F));
        return LayerDefinition.create(mesh, 64, 64);
    }

    @Override
    public void setupAnim(T entity, float limbSwing, float limbSwingAmount,
                          float ageInTicks, float netHeadYaw, float headPitch) {
        // 占位模型无动画
    }

    // 1.20.1 的抽象签名（浮点颜色分量）。不加 @Override，使另一版本仍可编译。
    public void renderToBuffer(PoseStack poseStack, VertexConsumer vertexConsumer,
                               int packedLight, int packedOverlay,
                               float red, float green, float blue, float alpha) {
        this.body.render(poseStack, vertexConsumer, packedLight, packedOverlay);
    }

    // 1.21.1 的抽象签名（打包整数颜色）。同样不加 @Override，按当前版本自动成为实现。
    public void renderToBuffer(PoseStack poseStack, VertexConsumer vertexConsumer,
                               int packedLight, int packedOverlay, int color) {
        this.body.render(poseStack, vertexConsumer, packedLight, packedOverlay);
    }
}
