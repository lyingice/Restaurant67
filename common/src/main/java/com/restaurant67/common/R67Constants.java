package com.restaurant67.common;

/**
 * 与加载器无关的常量与默认值。Forge 1.20.1 与 NeoForge 1.21.1 共用。
 * 本包（common）只允许使用纯 Java（java.*），禁止 import 任何 net.minecraft / 加载器类，
 * 以保证两版本共享同一份领域逻辑而不受 API 差异影响。
 */
public final class R67Constants {
    public static final String MOD_ID = "restaurant67";

    /** 领域半径（格），球形判定。 */
    public static final int DEFAULT_RADIUS = 16;
    /** 领域持续时间（tick），1200 = 60 秒。 */
    public static final int DEFAULT_DURATION_TICKS = 1200;
    /** 领域溃散/到期后的物品冷却（tick），1200 = 60 秒。 */
    public static final int DEFAULT_COOLDOWN_TICKS = 1200;
    /** 单维度同时活跃领域安全上限。每玩家至多 1 个领域由 owner 键保证（使用上限），此值仅防滥用。 */
    public static final int DEFAULT_MAX_ACTIVE = 8;

    /** 实体标签：免疫领域控制（黑名单，数据包可追加任意模组实体）。 */
    public static final String TAG_IMMUNE = "domain_immune";
    /** 实体标签：白名单模式下的可控实体（仿森罗物语石磨 millstone_bindable 的可扩展设计）。 */
    public static final String TAG_CONTROLLABLE = "domain_controllable";

    private R67Constants() {
    }
}
