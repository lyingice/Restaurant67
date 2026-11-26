package com.restaurant67.neoforge;

import com.restaurant67.common.R67Constants;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.monster.Creeper;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 服务端坐姿学习与判定。
 *
 * <p>客户端通过 {@code SitLearnPacket} 上报每种实体类型的渲染模型是否为人形（会弯腿），
 * 服务端只保存类型级结论，内存级、重启后由客户端重新上报。
 * 未学习过的类型退回 sitting_pose 标签 + 包围盒启发式。
 */
public final class SitLearning {

    /** 客户端明确上报"模型会弯腿"的类型（registry name）。 */
    public static final Set<String> learnedSit = ConcurrentHashMap.newKeySet();
    /** 客户端明确上报"模型不会弯腿"的类型，优先级最高，用于覆盖标签/启发式误判。 */
    public static final Set<String> learnedNonSit = ConcurrentHashMap.newKeySet();

    /** sitting_pose 标签：整合包可手动为特殊坐姿生物追加。 */
    private static final TagKey<EntityType<?>> TAG_SIT = TagKey.create(
            Registries.ENTITY_TYPE, ResourceLocation.fromNamespaceAndPath(R67Constants.MOD_ID, "sitting_pose"));

    /** 学习集合上限，避免恶意客户端无限上报撑爆内存。 */
    private static final int MAX_LEARNED_TYPES = 2048;

    private SitLearning() {
    }

    /** 记录某类型的坐姿结论；后到的客户端上报覆盖旧结论。 */
    public static void learn(ResourceLocation type, boolean sit) {
        String key = type.toString();
        boolean known = learnedSit.contains(key) || learnedNonSit.contains(key);
        if (!known && learnedSit.size() + learnedNonSit.size() >= MAX_LEARNED_TYPES) {
            return;
        }
        if (sit) {
            learnedNonSit.remove(key);
            learnedSit.add(key);
        } else {
            learnedSit.remove(key);
            learnedNonSit.add(key);
        }
    }

    /**
     * 服务端判定：该乘客是否按坐姿（低坐偏移）处理。
     * 优先级：客户端学习结果 &gt; sitting_pose 标签 &gt; 包围盒启发式。
     */
    public static boolean serverSeatFactor(Entity entity) {
        // 1.21.1 用内置注册表取类型 id（对模组实体同样有效）
        ResourceLocation type = BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType());
        if (type != null) {
            String key = type.toString();
            if (learnedNonSit.contains(key)) {
                return false;
            }
            if (learnedSit.contains(key)) {
                return true;
            }
        }
        return entity.getType().is(TAG_SIT) || heuristicSit(entity);
    }

    /** 启发式：常见人形生物体型，排除爬行者等非人形坐姿。 */
    private static boolean heuristicSit(Entity entity) {
        return entity.getBbWidth() <= 0.8D
                && entity.getBbHeight() >= 1.5D
                && entity.getBbHeight() <= 2.6D
                && !(entity instanceof Creeper);
    }
}
