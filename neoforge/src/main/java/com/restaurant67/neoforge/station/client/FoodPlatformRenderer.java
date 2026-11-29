package com.restaurant67.neoforge.station.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.restaurant67.common.R67Constants;
import com.restaurant67.neoforge.station.FoodPlatformEntity;
import com.restaurant67.neoforge.station.StationFoodGrid;
import com.restaurant67.neoforge.station.StationTower;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;

/**
 * 美食升降板渲染器：石板平台（放大到 6×6 对齐碰撞箱）+ 上方 3×3 九格食物/空木碗。
 */
public class FoodPlatformRenderer extends EntityRenderer<FoodPlatformEntity> {

    private static final ResourceLocation TEXTURE =
            ResourceLocation.fromNamespaceAndPath(R67Constants.MOD_ID, "textures/entity/food_platform.png");

    /** 模型基准是 2×2，放大 3 倍后与 6×6 碰撞箱一致（正好填满中央竖井）。 */
    private static final float PLATFORM_SCALE = 3.0F;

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
        poseStack.scale(PLATFORM_SCALE, 1.0F, PLATFORM_SCALE);
        VertexConsumer vertexConsumer = buffer.getBuffer(this.model.renderType(getTextureLocation(entity)));
        this.model.renderToBuffer(poseStack, vertexConsumer, packedLight, OverlayTexture.NO_OVERLAY,
                1.0F, 1.0F, 1.0F, 1.0F);
        poseStack.popPose();

        // 3×3 九格：食物本体或空木碗
        for (int cell = 0; cell < StationFoodGrid.CELLS; cell++) {
            ItemStack stack = entity.getCell(cell);
            if (stack.isEmpty()) {
                continue;
            }
            poseStack.pushPose();
            poseStack.translate(StationTower.cellOffsetX(cell), 0.33D, StationTower.cellOffsetZ(cell));
            poseStack.scale(0.55F, 0.55F, 0.55F);
            Minecraft.getInstance().getItemRenderer().renderStatic(stack, ItemDisplayContext.GROUND,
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
