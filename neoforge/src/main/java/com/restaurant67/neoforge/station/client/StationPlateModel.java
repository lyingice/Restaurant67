package com.restaurant67.neoforge.station.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.restaurant67.common.R67Constants;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;

/**
 * 站台版盘子模型。
 *
 * <p>几何直接采用用户用 Blockbench 5.2.3 导出的 plate.java（1.17+ Mojang mappings）：
 * 盘沿 10×10 + 内底 8×8 + 四片 45° 倒角，坐标与旋转均为 Blockbench 的导出结果，逐字保留。
 */
public class StationPlateModel<T extends Entity> extends EntityModel<T> {

    public static final ModelLayerLocation LAYER_LOCATION =
            new ModelLayerLocation(
                    ResourceLocation.fromNamespaceAndPath(R67Constants.MOD_ID, "station_plate"),
                    "main");

    private final ModelPart bone;
    private final ModelPart bbMain;

    public StationPlateModel(ModelPart root) {
        this.bone = root.getChild("bone");
        this.bbMain = root.getChild("bb_main");
    }

    public static LayerDefinition createBodyLayer() {
        MeshDefinition meshdefinition = new MeshDefinition();
        PartDefinition partdefinition = meshdefinition.getRoot();

        partdefinition.addOrReplaceChild("bone", CubeListBuilder.create()
                        .texOffs(0, 11).addBox(-4.0F, -1.0F, -4.0F, 8.0F, 1.0F, 8.0F, new CubeDeformation(0.0F))
                        .texOffs(0, 0).addBox(-5.0F, -2.0F, -5.0F, 10.0F, 1.0F, 10.0F, new CubeDeformation(0.0F)),
                PartPose.offset(0.0F, 24.0F, 0.0F));

        PartDefinition bbMain = partdefinition.addOrReplaceChild("bb_main",
                CubeListBuilder.create(), PartPose.offset(0.0F, 24.0F, 0.0F));

        bbMain.addOrReplaceChild("bevel_cube_r1", CubeListBuilder.create()
                        .texOffs(18, 29).addBox(-1.4142F, -1.0F, -4.0F, 1.4142F, 1.0F, 8.0F, new CubeDeformation(0.0F)),
                PartPose.offsetAndRotation(-4.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.7854F));

        bbMain.addOrReplaceChild("bevel_cube_r2", CubeListBuilder.create()
                        .texOffs(0, 29).addBox(-1.4142F, -1.0F, -4.0F, 1.4142F, 1.0F, 8.0F, new CubeDeformation(0.0F)),
                PartPose.offsetAndRotation(0.0F, 0.0F, -4.0F, -1.5708F, -0.7854F, 1.5708F));

        bbMain.addOrReplaceChild("bevel_cube_r3", CubeListBuilder.create()
                        .texOffs(18, 20).addBox(-1.4142F, -1.0F, -4.0F, 1.4142F, 1.0F, 8.0F, new CubeDeformation(0.0F)),
                PartPose.offsetAndRotation(4.0F, 0.0F, 0.0F, -3.1416F, 0.0F, 2.3562F));

        bbMain.addOrReplaceChild("bevel_cube_r4", CubeListBuilder.create()
                        .texOffs(0, 20).addBox(-1.4142F, -1.0F, -4.0F, 1.4142F, 1.0F, 8.0F, new CubeDeformation(0.0F)),
                PartPose.offsetAndRotation(0.0F, 0.0F, 4.0F, 1.5708F, 0.7854F, 1.5708F));

        return LayerDefinition.create(meshdefinition, 64, 64);
    }

    @Override
    public void setupAnim(T entity, float limbSwing, float limbSwingAmount, float ageInTicks,
                          float netHeadYaw, float headPitch) {
        // 静态摆件
    }

    // 1.20.1 浮点颜色签名
    public void renderToBuffer(PoseStack poseStack, VertexConsumer vertexConsumer, int packedLight,
                               int packedOverlay, float red, float green, float blue, float alpha) {
        this.bone.render(poseStack, vertexConsumer, packedLight, packedOverlay);
        this.bbMain.render(poseStack, vertexConsumer, packedLight, packedOverlay);
    }

    // 1.21.1 打包整数颜色签名（当前版本生效）
    public void renderToBuffer(PoseStack poseStack, VertexConsumer vertexConsumer, int packedLight,
                               int packedOverlay, int color) {
        this.bone.render(poseStack, vertexConsumer, packedLight, packedOverlay);
        this.bbMain.render(poseStack, vertexConsumer, packedLight, packedOverlay);
    }
}
