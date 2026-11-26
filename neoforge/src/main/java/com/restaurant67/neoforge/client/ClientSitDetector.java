package com.restaurant67.neoforge.client;

import com.restaurant67.neoforge.network.R67Network;
import com.restaurant67.neoforge.network.SitLearnPacket;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;

import java.util.HashSet;
import java.util.Set;

/**
 * 客户端坐姿模型识别（仅客户端加载）。
 *
 * <p>骑乘弯腿由 {@link HumanoidModel} 的 riding 姿态完成，因此"模型是 HumanoidModel"
 * 即视为有坐姿。1.21.1 的 getModel() 定义在 {@link LivingEntityRenderer} 上，
 * 需先判断渲染器类型再取模型。
 *
 * <p>每个实体类型只上报一次；模型不弯腿的类型上报 sit=false，
 * 由服务端 learnedNonSit 覆盖标签/启发式，防止爬行者等非人形生物被误伤。
 */
public final class ClientSitDetector {

    /** 已上报过的实体类型（registry name），避免每 tick 重复发包。 */
    private static final Set<String> reported = new HashSet<>();

    private ClientSitDetector() {
    }

    /** 渲染模型是否继承 HumanoidModel（骑乘时会自动弯腿）。 */
    public static boolean isSitModel(Entity entity) {
        EntityRenderer<?> renderer = Minecraft.getInstance()
                .getEntityRenderDispatcher().getRenderer(entity);
        return isSitRenderer(renderer);
    }

    /**
     * 识别并上报乘客类型，返回本 tick 应按坐姿处理的结论。
     * 渲染器尚未创建时不上报也不缓存，避免把未知类型误判为非坐姿。
     */
    public static boolean detectAndReport(Entity entity) {
        EntityRenderer<?> renderer = Minecraft.getInstance()
                .getEntityRenderDispatcher().getRenderer(entity);
        if (renderer == null) {
            return false;
        }
        boolean sit = isSitRenderer(renderer);
        // 1.21.1 用内置注册表取类型 id（对模组实体同样有效）
        ResourceLocation type = BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType());
        if (type != null && reported.add(type.toString())) {
            R67Network.sendToServer(new SitLearnPacket(type, sit));
        }
        return sit;
    }

    /** 模型类型判定：只有 LivingEntityRenderer 才持有 EntityModel。 */
    private static boolean isSitRenderer(EntityRenderer<?> renderer) {
        return renderer instanceof LivingEntityRenderer<?, ?> livingRenderer
                && livingRenderer.getModel() instanceof HumanoidModel<?>;
    }
}
