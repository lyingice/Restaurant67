package com.restaurant67.neoforge.sorcery.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.restaurant67.neoforge.sorcery.SorceryPortalEntity;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.resources.ResourceLocation;

/**
 * 传送门渲染器：实体本身不画模型，视觉完全由服务端粒子（PORTAL/END_ROD）表现。
 * TODO(美化)：后续可换成自定义传送门模型/贴图。
 */
public class SorceryPortalRenderer extends EntityRenderer<SorceryPortalEntity> {

    public SorceryPortalRenderer(EntityRendererProvider.Context context) {
        super(context);
    }

    @Override
    public void render(SorceryPortalEntity entity, float yaw, float partialTicks,
                       PoseStack poseStack, MultiBufferSource buffer, int packedLight) {
        // 无模型渲染（粒子由服务端驱动）
    }

    @Override
    public ResourceLocation getTextureLocation(SorceryPortalEntity entity) {
        // render 为空实现，此贴图不会被实际使用
        return TextureAtlas.LOCATION_BLOCKS;
    }
}
