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
 * 站台版草莓塔模型：四层渐缩、上下对齐叠放（与黄金巨蟒同一套基准与轮廓语言）。
 */
public class StationStrawberryTowerModel<T extends Entity> extends EntityModel<T> {

    public static final ModelLayerLocation LAYER_LOCATION =
            new ModelLayerLocation(
                    ResourceLocation.fromNamespaceAndPath(R67Constants.MOD_ID, "station_strawberry_tower"),
                    "main");

    private final ModelPart[] layers;

    public StationStrawberryTowerModel(ModelPart root) {
        this.layers = new ModelPart[]{
                root.getChild("l0"), root.getChild("l1"), root.getChild("l2"), root.getChild("l3")
        };
    }

    /** 四层渐缩，每层绕 Y 轴旋转 15° 递增，形成旋涡感。 */
    public static LayerDefinition createBodyLayer() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();
        // 四层自下而上对齐叠放：offset y=24 是 MC 实体模型的脚底基准，
        // 用 PartPose.rotation(...) 会把 offset 归零导致整座塔悬空到头顶上方
        root.addOrReplaceChild("l0", CubeListBuilder.create()
                        .texOffs(0, 0).addBox(-7.0F, -4.0F, -7.0F, 14.0F, 4.0F, 14.0F),
                PartPose.offset(0.0F, 24.0F, 0.0F));
        root.addOrReplaceChild("l1", CubeListBuilder.create()
                        .texOffs(0, 18).addBox(-5.5F, -8.0F, -5.5F, 11.0F, 4.0F, 11.0F),
                PartPose.offset(0.0F, 24.0F, 0.0F));
        root.addOrReplaceChild("l2", CubeListBuilder.create()
                        .texOffs(0, 33).addBox(-4.0F, -11.5F, -4.0F, 8.0F, 4.0F, 8.0F),
                PartPose.offset(0.0F, 24.0F, 0.0F));
        root.addOrReplaceChild("l3", CubeListBuilder.create()
                        .texOffs(0, 45).addBox(-2.5F, -14.5F, -2.5F, 5.0F, 3.0F, 5.0F),
                PartPose.offset(0.0F, 24.0F, 0.0F));
        return LayerDefinition.create(mesh, 64, 64);
    }

    @Override
    public void setupAnim(T entity, float limbSwing, float limbSwingAmount, float ageInTicks,
                          float netHeadYaw, float headPitch) {
        // 静态摆件：整体旋转在渲染器里做
    }

    // 1.20.1 浮点颜色签名（不加 @Override）
    public void renderToBuffer(PoseStack poseStack, VertexConsumer vertexConsumer, int packedLight,
                               int packedOverlay, float red, float green, float blue, float alpha) {
        for (ModelPart layer : this.layers) {
            layer.render(poseStack, vertexConsumer, packedLight, packedOverlay);
        }
    }

    // 1.21.1 打包整数颜色签名（同样不加 @Override，按当前版本生效）
    public void renderToBuffer(PoseStack poseStack, VertexConsumer vertexConsumer, int packedLight,
                               int packedOverlay, int color) {
        for (ModelPart layer : this.layers) {
            layer.render(poseStack, vertexConsumer, packedLight, packedOverlay);
        }
    }
}