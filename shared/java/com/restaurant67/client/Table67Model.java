package com.restaurant67.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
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
 * 67餐桌（桌+椅+餐盘+餐具+食物）模型。
 * 源自用户 Blockbench 5.2.2 导出（67.java，Mojang mappings），类名改为合法标识符。
 * 两版本共享：兼容 1.20.1 的浮点颜色 renderToBuffer 与 1.21.1 的整数颜色 renderToBuffer。
 */
public class Table67Model<T extends Entity> extends EntityModel<T> {
    public static final ModelLayerLocation LAYER_LOCATION =
            new ModelLayerLocation(ResourceLocation.fromNamespaceAndPath("restaurant67", "table_67"), "main");

    private final ModelPart desk;
    private final ModelPart plate;
    private final ModelPart tableware;
    private final ModelPart food;
    private final ModelPart chair;

    public Table67Model(ModelPart root) {
        this.desk = root.getChild("desk");
        this.plate = this.desk.getChild("plate");
        this.tableware = this.desk.getChild("tableware");
        this.food = this.desk.getChild("food");
        this.chair = root.getChild("chair");
    }

    public static LayerDefinition createBodyLayer() {
        MeshDefinition meshdefinition = new MeshDefinition();
        PartDefinition partdefinition = meshdefinition.getRoot();

        PartDefinition desk = partdefinition.addOrReplaceChild("desk", CubeListBuilder.create().texOffs(32, 54).addBox(-1.0F, -14.0F, -18.0F, 2.0F, 12.0F, 2.0F, new CubeDeformation(0.0F))
                .texOffs(0, 0).addBox(-1.0F, -16.0F, -27.0F, 2.0F, 1.0F, 20.0F, new CubeDeformation(0.0F)), PartPose.offset(0.0F, 24.0F, 0.0F));

        PartDefinition cube_r1 = desk.addOrReplaceChild("cube_r1", CubeListBuilder.create().texOffs(0, 21).addBox(-1.0F, -1.0F, -10.0F, 2.0F, 1.0F, 20.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(0.0F, -15.0F, -17.0F, 0.0F, 1.5708F, 0.0F));

        PartDefinition cube_r2 = desk.addOrReplaceChild("cube_r2", CubeListBuilder.create().texOffs(40, 42).addBox(-6.0F, -1.0F, -8.0F, 10.0F, 1.0F, 10.0F, new CubeDeformation(0.0F))
                .texOffs(0, 42).addBox(-6.0F, 12.0F, -8.0F, 10.0F, 2.0F, 10.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(-1.5F, -14.0F, -14.0F, 0.0F, -0.7854F, 0.0F));

        PartDefinition bevel_cube_r1 = desk.addOrReplaceChild("bevel_cube_r1", CubeListBuilder.create().texOffs(70, 71).addBox(-1.5637F, -9.0F, -0.5F, 1.5637F, 9.0F, 1.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(-9.9256F, -15.5F, -19.562F, -1.5708F, 1.5232F, 0.0F));
        PartDefinition bevel_cube_r2 = desk.addOrReplaceChild("bevel_cube_r2", CubeListBuilder.create().texOffs(40, 74).addBox(-1.4307F, -9.0F, -0.5F, 1.4307F, 9.0F, 1.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(-9.7025F, -15.5F, -20.9752F, -1.5708F, 1.4142F, 0.0F));
        PartDefinition bevel_cube_r3 = desk.addOrReplaceChild("bevel_cube_r3", CubeListBuilder.create().texOffs(56, 77).addBox(-1.318F, -9.0F, -0.5F, 1.318F, 9.0F, 1.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(-9.3306F, -15.5F, -22.2397F, -1.5708F, 1.2847F, 0.0F));
        PartDefinition bevel_cube_r4 = desk.addOrReplaceChild("bevel_cube_r4", CubeListBuilder.create().texOffs(80, 0).addBox(-1.2312F, -9.0F, -0.5F, 1.2312F, 9.0F, 1.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(-8.8099F, -15.5F, -23.3554F, -1.5708F, 1.1342F, 0.0F));
        PartDefinition bevel_cube_r5 = desk.addOrReplaceChild("bevel_cube_r5", CubeListBuilder.create().texOffs(80, 20).addBox(-1.1761F, -9.0F, -0.5F, 1.1761F, 9.0F, 1.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(-8.1405F, -15.5F, -24.3223F, -1.5708F, 0.9653F, 0.0F));
        PartDefinition bevel_cube_r6 = desk.addOrReplaceChild("bevel_cube_r6", CubeListBuilder.create().texOffs(0, 82).addBox(-1.1571F, -9.0F, -0.5F, 1.1571F, 9.0F, 1.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(-7.3223F, -15.5F, -25.1405F, -1.5708F, 0.7854F, 0.0F));
        PartDefinition bevel_cube_r7 = desk.addOrReplaceChild("bevel_cube_r7", CubeListBuilder.create().texOffs(80, 70).addBox(-1.1761F, -9.0F, -0.5F, 1.1761F, 9.0F, 1.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(-6.3554F, -15.5F, -25.8099F, -1.5708F, 0.6055F, 0.0F));
        PartDefinition bevel_cube_r8 = desk.addOrReplaceChild("bevel_cube_r8", CubeListBuilder.create().texOffs(36, 78).addBox(-1.2312F, -9.0F, -0.5F, 1.2312F, 9.0F, 1.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(-5.2397F, -15.5F, -26.3306F, -1.5708F, 0.4366F, 0.0F));
        PartDefinition bevel_cube_r9 = desk.addOrReplaceChild("bevel_cube_r9", CubeListBuilder.create().texOffs(76, 73).addBox(-1.318F, -9.0F, -0.5F, 1.318F, 9.0F, 1.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(-3.9752F, -15.5F, -26.7025F, -1.5708F, 0.2861F, 0.0F));
        PartDefinition bevel_cube_r10 = desk.addOrReplaceChild("bevel_cube_r10", CubeListBuilder.create().texOffs(24, 73).addBox(-1.4307F, -9.0F, -0.5F, 1.4307F, 9.0F, 1.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(-2.562F, -15.5F, -26.9256F, -1.5708F, 0.1566F, 0.0F));
        PartDefinition bevel_cube_r11 = desk.addOrReplaceChild("bevel_cube_r11", CubeListBuilder.create().texOffs(0, 72).addBox(-1.5638F, -9.0F, -0.5F, 1.5638F, 9.0F, 1.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(-1.0F, -15.5F, -27.0F, -1.5708F, 0.0476F, 0.0F));
        PartDefinition bevel_cube_r12 = desk.addOrReplaceChild("bevel_cube_r12", CubeListBuilder.create().texOffs(18, 68).addBox(-1.5638F, -9.0F, -0.5F, 1.5638F, 9.0F, 1.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(9.9256F, -15.5F, -19.562F, -1.5708F, 1.5232F, 3.1416F));
        PartDefinition bevel_cube_r13 = desk.addOrReplaceChild("bevel_cube_r13", CubeListBuilder.create().texOffs(76, 0).addBox(-1.4307F, -9.0F, -0.5F, 1.4307F, 9.0F, 1.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(9.7025F, -15.5F, -20.9752F, -1.5708F, 1.4142F, 3.1416F));
        PartDefinition bevel_cube_r14 = desk.addOrReplaceChild("bevel_cube_r14", CubeListBuilder.create().texOffs(76, 63).addBox(-1.318F, -9.0F, -0.5F, 1.318F, 9.0F, 1.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(9.3306F, -15.5F, -22.2397F, -1.5708F, 1.2847F, 3.1416F));
        PartDefinition bevel_cube_r15 = desk.addOrReplaceChild("bevel_cube_r15", CubeListBuilder.create().texOffs(60, 77).addBox(-1.2312F, -9.0F, -0.5F, 1.2312F, 9.0F, 1.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(8.8099F, -15.5F, -23.3554F, -1.5708F, 1.1342F, 3.1416F));
        PartDefinition bevel_cube_r16 = desk.addOrReplaceChild("bevel_cube_r16", CubeListBuilder.create().texOffs(80, 50).addBox(-1.1761F, -9.0F, -0.5F, 1.1761F, 9.0F, 1.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(8.1405F, -15.5F, -24.3223F, -1.5708F, 0.9653F, 3.1416F));
        PartDefinition bevel_cube_r17 = desk.addOrReplaceChild("bevel_cube_r17", CubeListBuilder.create().texOffs(72, 81).addBox(-1.1571F, -9.0F, -0.5F, 1.1571F, 9.0F, 1.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(7.3223F, -15.5F, -25.1405F, -1.5708F, 0.7854F, 3.1416F));
        PartDefinition bevel_cube_r18 = desk.addOrReplaceChild("bevel_cube_r18", CubeListBuilder.create().texOffs(80, 40).addBox(-1.1761F, -9.0F, -0.5F, 1.1761F, 9.0F, 1.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(6.3554F, -15.5F, -25.8099F, -1.5708F, 0.6055F, 3.1416F));
        PartDefinition bevel_cube_r19 = desk.addOrReplaceChild("bevel_cube_r19", CubeListBuilder.create().texOffs(32, 78).addBox(-1.2312F, -9.0F, -0.5F, 1.2312F, 9.0F, 1.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(5.2397F, -15.5F, -26.3306F, -1.5708F, 0.4366F, 3.1416F));
        PartDefinition bevel_cube_r20 = desk.addOrReplaceChild("bevel_cube_r20", CubeListBuilder.create().texOffs(76, 53).addBox(-1.318F, -9.0F, -0.5F, 1.318F, 9.0F, 1.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(3.9752F, -15.5F, -26.7025F, -1.5708F, 0.2861F, 3.1416F));
        PartDefinition bevel_cube_r21 = desk.addOrReplaceChild("bevel_cube_r21", CubeListBuilder.create().texOffs(6, 72).addBox(-1.4307F, -9.0F, -0.5F, 1.4307F, 9.0F, 1.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(2.562F, -15.5F, -26.9256F, -1.5708F, 0.1566F, 3.1416F));
        PartDefinition bevel_cube_r22 = desk.addOrReplaceChild("bevel_cube_r22", CubeListBuilder.create().texOffs(64, 71).addBox(-1.5637F, -9.0F, -0.5F, 1.5637F, 9.0F, 1.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(1.0F, -15.5F, -27.0F, -1.5708F, 0.0476F, 3.1416F));
        PartDefinition bevel_cube_r23 = desk.addOrReplaceChild("bevel_cube_r23", CubeListBuilder.create().texOffs(12, 68).addBox(-1.5637F, -9.0F, -0.5F, 1.5637F, 9.0F, 1.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(-9.9256F, -15.5F, -14.438F, 1.5708F, -1.5232F, 0.0F));
        PartDefinition bevel_cube_r24 = desk.addOrReplaceChild("bevel_cube_r24", CubeListBuilder.create().texOffs(48, 74).addBox(-1.4307F, -9.0F, -0.5F, 1.4307F, 9.0F, 1.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(-9.7025F, -15.5F, -13.0248F, 1.5708F, -1.4142F, 0.0F));
        PartDefinition bevel_cube_r25 = desk.addOrReplaceChild("bevel_cube_r25", CubeListBuilder.create().texOffs(76, 10).addBox(-1.318F, -9.0F, -0.5F, 1.318F, 9.0F, 1.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(-9.3306F, -15.5F, -11.7603F, 1.5708F, -1.2847F, 0.0F));
        PartDefinition bevel_cube_r26 = desk.addOrReplaceChild("bevel_cube_r26", CubeListBuilder.create().texOffs(10, 78).addBox(-1.2312F, -9.0F, -0.5F, 1.2312F, 9.0F, 1.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(-8.8099F, -15.5F, -10.6446F, 1.5708F, -1.1342F, 0.0F));
        PartDefinition bevel_cube_r27 = desk.addOrReplaceChild("bevel_cube_r27", CubeListBuilder.create().texOffs(80, 80).addBox(-1.1761F, -9.0F, -0.5F, 1.1761F, 9.0F, 1.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(-8.1405F, -15.5F, -9.6777F, 1.5708F, -0.9653F, 0.0F));
        PartDefinition bevel_cube_r28 = desk.addOrReplaceChild("bevel_cube_r28", CubeListBuilder.create().texOffs(68, 81).addBox(-1.1571F, -9.0F, -0.5F, 1.1571F, 9.0F, 1.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(-7.3223F, -15.5F, -8.8595F, 1.5708F, -0.7854F, 0.0F));
        PartDefinition bevel_cube_r29 = desk.addOrReplaceChild("bevel_cube_r29", CubeListBuilder.create().texOffs(80, 10).addBox(-1.1761F, -9.0F, -0.5F, 1.1761F, 9.0F, 1.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(-6.3554F, -15.5F, -8.1901F, 1.5708F, -0.6055F, 0.0F));
        PartDefinition bevel_cube_r30 = desk.addOrReplaceChild("bevel_cube_r30", CubeListBuilder.create().texOffs(28, 78).addBox(-1.2312F, -9.0F, -0.5F, 1.2312F, 9.0F, 1.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(-5.2397F, -15.5F, -7.6694F, 1.5708F, -0.4366F, 0.0F));
        PartDefinition bevel_cube_r31 = desk.addOrReplaceChild("bevel_cube_r31", CubeListBuilder.create().texOffs(76, 30).addBox(-1.318F, -9.0F, -0.5F, 1.318F, 9.0F, 1.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(-3.9752F, -15.5F, -7.2975F, 1.5708F, -0.2861F, 0.0F));
        PartDefinition bevel_cube_r32 = desk.addOrReplaceChild("bevel_cube_r32", CubeListBuilder.create().texOffs(72, 0).addBox(-1.4307F, -9.0F, -0.5F, 1.4307F, 9.0F, 1.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(-2.562F, -15.5F, -7.0744F, 1.5708F, -0.1566F, 0.0F));
        PartDefinition bevel_cube_r33 = desk.addOrReplaceChild("bevel_cube_r33", CubeListBuilder.create().texOffs(70, 61).addBox(-1.5638F, -9.0F, -0.5F, 1.5638F, 9.0F, 1.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(-1.0F, -15.5F, -7.0F, 1.5708F, -0.0476F, 0.0F));
        PartDefinition bevel_cube_r34 = desk.addOrReplaceChild("bevel_cube_r34", CubeListBuilder.create().texOffs(70, 18).addBox(-1.5638F, -9.0F, -0.5F, 1.5638F, 9.0F, 1.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(2.562F, -15.5F, -7.0744F, 1.5708F, 0.0476F, 0.0F));
        PartDefinition bevel_cube_r35 = desk.addOrReplaceChild("bevel_cube_r35", CubeListBuilder.create().texOffs(44, 74).addBox(-1.4307F, -9.0F, -0.5F, 1.4307F, 9.0F, 1.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(3.9752F, -15.5F, -7.2975F, 1.5708F, 0.1566F, 0.0F));
        PartDefinition bevel_cube_r36 = desk.addOrReplaceChild("bevel_cube_r36", CubeListBuilder.create().texOffs(76, 20).addBox(-1.318F, -9.0F, -0.5F, 1.318F, 9.0F, 1.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(5.2397F, -15.5F, -7.6694F, 1.5708F, 0.2861F, 0.0F));
        PartDefinition bevel_cube_r37 = desk.addOrReplaceChild("bevel_cube_r37", CubeListBuilder.create().texOffs(14, 78).addBox(-1.2312F, -9.0F, -0.5F, 1.2312F, 9.0F, 1.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(6.3554F, -15.5F, -8.1901F, 1.5708F, 0.4366F, 0.0F));
        PartDefinition bevel_cube_r38 = desk.addOrReplaceChild("bevel_cube_r38", CubeListBuilder.create().texOffs(80, 30).addBox(-1.1761F, -9.0F, -0.5F, 1.1761F, 9.0F, 1.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(7.3223F, -15.5F, -8.8595F, 1.5708F, 0.6055F, 0.0F));
        PartDefinition bevel_cube_r39 = desk.addOrReplaceChild("bevel_cube_r39", CubeListBuilder.create().texOffs(64, 81).addBox(-1.1571F, -9.0F, -0.5F, 1.1571F, 9.0F, 1.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(8.1405F, -15.5F, -9.6777F, 1.5708F, 0.7854F, 0.0F));
        PartDefinition bevel_cube_r40 = desk.addOrReplaceChild("bevel_cube_r40", CubeListBuilder.create().texOffs(18, 78).addBox(-1.2312F, -9.0F, -0.5F, 1.2312F, 9.0F, 1.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(9.3306F, -15.5F, -11.7603F, 1.5708F, 1.1342F, 0.0F));
        PartDefinition bevel_cube_r41 = desk.addOrReplaceChild("bevel_cube_r41", CubeListBuilder.create().texOffs(80, 60).addBox(-1.1761F, -9.0F, -0.5F, 1.1761F, 9.0F, 1.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(8.8099F, -15.5F, -10.6446F, 1.5708F, 0.9653F, 0.0F));
        PartDefinition bevel_cube_r42 = desk.addOrReplaceChild("bevel_cube_r42", CubeListBuilder.create().texOffs(30, 68).addBox(-1.5638F, -9.0F, -0.5F, 1.5638F, 9.0F, 1.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(10.0F, -15.5F, -16.0F, 1.5708F, 1.5232F, 0.0F));
        PartDefinition bevel_cube_r43 = desk.addOrReplaceChild("bevel_cube_r43", CubeListBuilder.create().texOffs(52, 77).addBox(-1.318F, -9.0F, -0.5F, 1.318F, 9.0F, 1.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(9.7025F, -15.5F, -13.0248F, 1.5708F, 1.2847F, 0.0F));
        PartDefinition bevel_cube_r44 = desk.addOrReplaceChild("bevel_cube_r44", CubeListBuilder.create().texOffs(36, 68).addBox(-1.4307F, -9.0F, -0.5F, 1.4307F, 9.0F, 1.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(9.9256F, -15.5F, -14.438F, 1.5708F, 1.4142F, 0.0F));

        PartDefinition plate = desk.addOrReplaceChild("plate", CubeListBuilder.create().texOffs(44, 30).addBox(-2.0F, -17.0F, -14.0F, 5.0F, 1.0F, 5.0F, new CubeDeformation(0.0F))
                .texOffs(40, 53).addBox(3.0F, -18.0F, -15.0F, 1.0F, 1.0F, 7.0F, new CubeDeformation(0.0F))
                .texOffs(0, 54).addBox(-3.0F, -18.0F, -15.0F, 1.0F, 1.0F, 7.0F, new CubeDeformation(0.0F)), PartPose.offset(0.0F, 0.0F, 0.0F));

        PartDefinition bevel_cube_r45 = plate.addOrReplaceChild("bevel_cube_r45", CubeListBuilder.create().texOffs(44, 36).addBox(-1.4142F, -1.0F, -2.5F, 1.4142F, 1.0F, 5.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(0.5F, -17.0F, -8.0F, 1.5708F, -0.7854F, -1.5708F));
        PartDefinition bevel_cube_r46 = plate.addOrReplaceChild("bevel_cube_r46", CubeListBuilder.create().texOffs(56, 36).addBox(-1.4142F, -1.0F, -2.5F, 1.4142F, 1.0F, 5.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(-2.0F, -16.0F, -11.5F, 0.0F, 0.0F, 0.7854F));
        PartDefinition bevel_cube_r47 = plate.addOrReplaceChild("bevel_cube_r47", CubeListBuilder.create().texOffs(52, 61).addBox(-1.4142F, -1.0F, -2.5F, 1.4142F, 1.0F, 5.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(3.0F, -16.0F, -11.5F, -3.1416F, 0.0F, 2.3562F));
        PartDefinition bevel_cube_r48 = plate.addOrReplaceChild("bevel_cube_r48", CubeListBuilder.create().texOffs(0, 62).addBox(-1.4142F, -1.0F, -2.5F, 1.4142F, 1.0F, 5.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(0.5F, -16.0F, -14.0F, -1.5708F, -0.7854F, 1.5708F));
        PartDefinition cube_r3 = plate.addOrReplaceChild("cube_r3", CubeListBuilder.create().texOffs(56, 53).addBox(3.0F, -1.0F, -2.0F, 1.0F, 1.0F, 7.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(2.0F, -17.0F, -12.0F, 0.0F, -1.5708F, 0.0F));
        PartDefinition cube_r4 = plate.addOrReplaceChild("cube_r4", CubeListBuilder.create().texOffs(16, 54).addBox(-1.0F, 0.0F, 0.0F, 1.0F, 1.0F, 7.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(4.0F, -18.0F, -14.0F, 0.0F, -1.5708F, 0.0F));

        PartDefinition tableware = desk.addOrReplaceChild("tableware", CubeListBuilder.create().texOffs(12, 62).addBox(-5.0F, -16.5F, -13.0F, 1.0F, 1.0F, 5.0F, new CubeDeformation(0.0F))
                .texOffs(64, 30).addBox(4.5F, -16.25F, -16.0F, 2.0F, 0.0F, 4.0F, new CubeDeformation(0.0F))
                .texOffs(68, 34).addBox(5.0F, -16.5F, -12.0F, 1.0F, 1.0F, 3.0F, new CubeDeformation(0.0F))
                .texOffs(68, 28).addBox(-5.5F, -16.25F, -15.0F, 2.0F, 0.0F, 2.0F, new CubeDeformation(0.0F)), PartPose.offset(0.0F, 0.0F, 0.0F));

        PartDefinition food = desk.addOrReplaceChild("food", CubeListBuilder.create().texOffs(0, 68).addBox(-1.0F, -18.0F, -13.0F, 3.0F, 1.0F, 3.0F, new CubeDeformation(0.0F))
                .texOffs(68, 38).addBox(-0.5F, -19.0F, -12.5F, 2.0F, 1.0F, 2.0F, new CubeDeformation(0.0F))
                .texOffs(64, 34).addBox(0.0F, -20.0F, -12.0F, 1.0F, 1.0F, 1.0F, new CubeDeformation(0.0F)), PartPose.offset(0.0F, 0.0F, 0.0F));

        PartDefinition chair = partdefinition.addOrReplaceChild("chair", CubeListBuilder.create().texOffs(44, 0).addBox(-5.75F, -9.0F, 4.0F, 12.0F, 1.0F, 2.0F, new CubeDeformation(0.0F))
                .texOffs(44, 15).addBox(-6.25F, -9.0F, -6.0F, 12.0F, 1.0F, 2.0F, new CubeDeformation(0.0F))
                .texOffs(44, 12).addBox(-5.75F, -9.0F, -4.0F, 12.0F, 1.0F, 2.0F, new CubeDeformation(0.0F))
                .texOffs(44, 9).addBox(-6.0F, -9.0F, -2.0F, 12.0F, 1.0F, 2.0F, new CubeDeformation(0.0F))
                .texOffs(44, 6).addBox(-5.5F, -9.0F, 0.0F, 12.0F, 1.0F, 2.0F, new CubeDeformation(0.0F))
                .texOffs(44, 3).addBox(-6.25F, -9.0F, 2.0F, 12.0F, 1.0F, 2.0F, new CubeDeformation(0.0F))
                .texOffs(44, 27).addBox(-5.5F, -19.55F, 5.0F, 11.0F, 2.0F, 1.0F, new CubeDeformation(0.0F))
                .texOffs(44, 24).addBox(-5.5F, -15.85F, 5.0F, 11.0F, 2.0F, 1.0F, new CubeDeformation(0.0F))
                .texOffs(40, 61).addBox(2.0F, -20.0F, 6.0F, 2.0F, 12.0F, 1.0F, new CubeDeformation(0.0F))
                .texOffs(46, 61).addBox(-4.0F, -20.0F, 6.0F, 2.0F, 12.0F, 1.0F, new CubeDeformation(0.0F)), PartPose.offset(0.0F, 24.0F, 0.0F));

        PartDefinition cube_r5 = chair.addOrReplaceChild("cube_r5", CubeListBuilder.create().texOffs(44, 21).addBox(1.0F, -1.0F, 0.0F, 11.0F, 1.0F, 2.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(1.0F, -7.0F, 6.75F, 0.0F, 1.5708F, 0.0F));
        PartDefinition cube_r6 = chair.addOrReplaceChild("cube_r6", CubeListBuilder.create().texOffs(44, 18).addBox(1.0F, -1.0F, 0.0F, 11.0F, 1.0F, 2.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(-2.75F, -7.0F, 6.75F, 0.0F, 1.5708F, 0.0F));
        PartDefinition cube_r7 = chair.addOrReplaceChild("cube_r7", CubeListBuilder.create().texOffs(24, 62).addBox(-1.0F, -9.0F, -1.0F, 1.0F, 9.0F, 2.0F, new CubeDeformation(0.0F))
                .texOffs(52, 67).addBox(-1.0F, -8.0F, 7.0F, 1.0F, 8.0F, 2.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(5.5F, 0.0F, -4.0F, 0.0F, 0.0F, -0.0873F));
        PartDefinition cube_r8 = chair.addOrReplaceChild("cube_r8", CubeListBuilder.create().texOffs(58, 67).addBox(-1.0F, -8.0F, -1.0F, 1.0F, 8.0F, 2.0F, new CubeDeformation(0.0F))
                .texOffs(64, 61).addBox(-1.0F, -8.0F, 7.0F, 1.0F, 8.0F, 2.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(-4.5F, 0.0F, -4.0F, 0.0F, 0.0F, 0.0873F));

        return LayerDefinition.create(meshdefinition, 128, 128);
    }

    @Override
    public void setupAnim(T entity, float limbSwing, float limbSwingAmount, float ageInTicks, float netHeadYaw, float headPitch) {
    }

    // 1.20.1 的抽象签名（浮点颜色分量）。不加 @Override，使另一版本仍可编译；
    // 内部统一走 ModelPart 的 4 参 render（两版本均存在，默认白色）。
    public void renderToBuffer(PoseStack poseStack, VertexConsumer vertexConsumer, int packedLight, int packedOverlay,
                               float red, float green, float blue, float alpha) {
        desk.render(poseStack, vertexConsumer, packedLight, packedOverlay);
        chair.render(poseStack, vertexConsumer, packedLight, packedOverlay);
    }

    // 1.21.1 的抽象签名（打包整数颜色）。同样不加 @Override，按当前版本自动成为实现。
    public void renderToBuffer(PoseStack poseStack, VertexConsumer vertexConsumer, int packedLight, int packedOverlay,
                               int color) {
        desk.render(poseStack, vertexConsumer, packedLight, packedOverlay);
        chair.render(poseStack, vertexConsumer, packedLight, packedOverlay);
    }
}
