package com.restaurant67.neoforge;

import com.restaurant67.common.R67Constants;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;

/**
 * 成（进度）手动授予。
 *
 * <p>Minecraft 的自定义触发条件需要注册 Codec，成本较高；这里统一用
 * {@code minecraft:impossible} 触发器 + 代码显式授予，criterion 名固定为 {@code manual}。
 * 获得物品类的成就在 JSON 里走 {@code inventory_changed}，不需要这里处理。
 */
public final class R67Advancements {

    /** 手动授予 criterion 名，必须与 advancements/*.json 里的键一致。 */
    public static final String MANUAL = "manual";

    private R67Advancements() {
    }

    /** 给玩家授予指定成就；成就不存在时静默跳过（例如资源包被替换）。 */
    public static void award(ServerPlayer player, String id) {
        if (player == null || player.getServer() == null) {
            return;
        }
        var advancement = player.getServer().getAdvancements()
                .get(ResourceLocation.fromNamespaceAndPath(R67Constants.MOD_ID, id));
        if (advancement != null) {
            player.getAdvancements().award(advancement, MANUAL);
        }
    }
}