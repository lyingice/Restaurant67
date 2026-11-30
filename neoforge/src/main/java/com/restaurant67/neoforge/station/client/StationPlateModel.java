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
 * 站台版盘子模型：由用户提供的 plate.bbmodel 按部件逐个转换而来。
 *
 * <p>按 plate.bbmodel 的「10×10 外沿 + 8×8 内盘」尺寸重建：底盘下沉做内凹，四条边沿抬高，
 * 四角加 45° 斜条把方角切成八边形（bbmodel 里 bevel 部件的旋转是 Blockbench 内部坐标，
 * 直接搬运会穿到盘面下方，因此这里用等价几何重做）。
 */
public class StationPlateModel<T extends Entity> extends EntityModel<T> {

    public static final ModelLayerLocation LAYER_LOCATION =
            new ModelLayerLocation(
                    ResourceLocation.fromNamespaceAndPath(R67Constants.MOD_ID, "station_plate"),
                    "main");

    private final ModelPart root;

    public StationPlateModel(ModelPart root) {
        this.root = root;
    }

    public static LayerDefinition createBodyLayer() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();
        // 坐标说明：MC 实体模型里 y 负值向上，offset y=24 是脚底基准。
        // 上层：10×10 外环（4 条边），y -2~-1，是盘沿
        root.addOrReplaceChild("rimN", CubeListBuilder.create()
                        .texOffs(0, 0).addBox(-5F, -2F, -5F, 10F, 1F, 1F),
                PartPose.offset(0F, 24F, 0F));
        root.addOrReplaceChild("rimS", CubeListBuilder.create()
                        .texOffs(0, 0).addBox(-5F, -2F, 4F, 10F, 1F, 1F),
                PartPose.offset(0F, 24F, 0F));
        root.addOrReplaceChild("rimW", CubeListBuilder.create()
                        .texOffs(0, 0).addBox(-5F, -2F, -4F, 1F, 1F, 8F),
                PartPose.offset(0F, 24F, 0F));
        root.addOrReplaceChild("rimE", CubeListBuilder.create()
                        .texOffs(0, 0).addBox(4F, -2F, -4F, 1F, 1F, 8F),
                PartPose.offset(0F, 24F, 0F));
        // 下层：8×8 内底，y -1~0，比盘沿低 1 个单位 → 从上方看是凹盘
        root.addOrReplaceChild("floor", CubeListBuilder.create()
                        .texOffs(0, 0).addBox(-4F, -1F, -4F, 8F, 1F, 8F),
                PartPose.offset(0F, 24F, 0F));
        // 四角 45° 斜条：把 10×10 的方角切成八边形，与盘沿同层
        float bevelLen = 4.14F;
        float half = bevelLen / 2.0F;
        float corner = 3.535F;
        float r45 = (float) Math.toRadians(45.0D);
        root.addOrReplaceChild("bevelPP", CubeListBuilder.create()
                        .texOffs(0, 0).addBox(-0.5F, -2F, -half, 1F, 1F, bevelLen),
                PartPose.offsetAndRotation(corner, 24F, corner, 0F, -r45, 0F));
        root.addOrReplaceChild("bevelNN", CubeListBuilder.create()
                        .texOffs(0, 0).addBox(-0.5F, -2F, -half, 1F, 1F, bevelLen),
                PartPose.offsetAndRotation(-corner, 24F, -corner, 0F, -r45, 0F));
        root.addOrReplaceChild("bevelPN", CubeListBuilder.create()
                        .texOffs(0, 0).addBox(-0.5F, -2F, -half, 1F, 1F, bevelLen),
                PartPose.offsetAndRotation(corner, 24F, -corner, 0F, r45, 0F));
        root.addOrReplaceChild("bevelNP", CubeListBuilder.create()
                        .texOffs(0, 0).addBox(-0.5F, -2F, -half, 1F, 1F, bevelLen),
                PartPose.offsetAndRotation(-corner, 24F, corner, 0F, r45, 0F));
        return LayerDefinition.create(mesh, 64, 64);
    }

    @Override
    public void setupAnim(T entity, float limbSwing, float limbSwingAmount, float ageInTicks,
                          float netHeadYaw, float headPitch) {
        // 静态摆件
    }

    // 1.20.1 浮点颜色签名
    public void renderToBuffer(PoseStack poseStack, VertexConsumer vertexConsumer, int packedLight,
                               int packedOverlay, float red, float green, float blue, float alpha) {
        this.root.render(poseStack, vertexConsumer, packedLight, packedOverlay);
    }

    // 1.21.1 打包整数颜色签名（当前版本生效）
    public void renderToBuffer(PoseStack poseStack, VertexConsumer vertexConsumer, int packedLight,
                               int packedOverlay, int color) {
        this.root.render(poseStack, vertexConsumer, packedLight, packedOverlay);
    }
}