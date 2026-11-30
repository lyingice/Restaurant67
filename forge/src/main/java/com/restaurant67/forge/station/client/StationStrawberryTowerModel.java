package com.restaurant67.forge.station.client;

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
 * 站台版草莓塔模型：四层渐缩 + 每层绕 Y 轴递增旋转，形成「旋涡塔」造型。
 *
 * <p>与黄金巨蟒共用「渐缩四层」的轮廓语言，但去掉眼睛、每层错开角度，
 * 视觉上是红棕色的螺旋塔，对应 MJ宇宙 原梗里的「草莓塔」。
 */
public class StationStrawberryTowerModel<T extends Entity> extends EntityModel<T> {

    public static final ModelLayerLocation LAYER_LOCATION =
            new ModelLayerLocation(new ResourceLocation(R67Constants.MOD_ID, "station_strawberry_tower"), "main");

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
        float step = (float) Math.toRadians(15.0D);
        root.addOrReplaceChild("l0", CubeListBuilder.create()
                        .texOffs(0, 0).addBox(-7.0F, -4.0F, -7.0F, 14.0F, 4.0F, 14.0F),
                PartPose.rotation(0.0F, 0.0F, 0.0F));
        root.addOrReplaceChild("l1", CubeListBuilder.create()
                        .texOffs(0, 18).addBox(-5.5F, -8.0F, -5.5F, 11.0F, 4.0F, 11.0F),
                PartPose.rotation(0.0F, step, 0.0F));
        root.addOrReplaceChild("l2", CubeListBuilder.create()
                        .texOffs(0, 33).addBox(-4.0F, -11.5F, -4.0F, 8.0F, 4.0F, 8.0F),
                PartPose.rotation(0.0F, step * 2.0F, 0.0F));
        root.addOrReplaceChild("l3", CubeListBuilder.create()
                        .texOffs(0, 45).addBox(-2.5F, -14.5F, -2.5F, 5.0F, 3.0F, 5.0F),
                PartPose.rotation(0.0F, step * 3.0F, 0.0F));
        return LayerDefinition.create(mesh, 64, 64);
    }

    @Override
    public void setupAnim(T entity, float limbSwing, float limbSwingAmount, float ageInTicks,
                          float netHeadYaw, float headPitch) {
        // 静态摆件：不做骨骼动画，整体旋转在渲染器里做
    }

    @Override
    public void renderToBuffer(PoseStack poseStack, VertexConsumer buffer, int packedLight,
                               int packedOverlay, float red, float green, float blue, float alpha) {
        for (ModelPart layer : this.layers) {
            layer.render(poseStack, buffer, packedLight, packedOverlay, red, green, blue, alpha);
        }
    }
}
