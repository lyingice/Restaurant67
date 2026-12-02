package com.restaurant67.forge.station;

import net.minecraftforge.common.ForgeConfigSpec;

/**
 * 饥饿站台模块自带配置（不改共享 R67Config）。
 *
 * <p>由 {@link StationRegistries#register} 在模组构造阶段注册为 SERVER 配置（与共享 COMMON 配置互不冲突）。
 * 需求：领域持续时间延长到原先（2400t = 120s）的 3 倍，并提供配置项可调。
 */
public final class StationConfig {

    /** 原基线持续时间（tick），2400 = 120 秒。 */
    public static final int BASE_DURATION_TICKS = 2400;
    /** 默认持续时间 = 基线 × 3 = 7200t = 360 秒。 */
    public static final int DEFAULT_DURATION_TICKS = BASE_DURATION_TICKS * 3;
    /** 默认冷却（tick）。 */
    public static final int DEFAULT_COOLDOWN_TICKS = 1200;
    /** 默认平台下降间隔（tick），200 = 10 秒一层。 */
    public static final int DEFAULT_DESCENT_INTERVAL_TICKS = 200;
    /** 默认饥饿致死时限（tick），3000 = 150 秒（大于一轮 12 层的 2400t，允许漏掉一轮）。 */
    public static final int DEFAULT_STARVE_TIMEOUT_TICKS = 3000;
    /** 食物吃空后，每格变成草莓塔的百分比（第一格必定是草莓塔）。 */
    public static final int DEFAULT_STRAWBERRY_CHANCE = 30;
    /** 每层自动补充的原版生物数量（0 = 关闭）。 */
    public static final int DEFAULT_NPC_PER_FLOOR = 2;
    /** 入场券拉人半径（格）：使用票时把范围内玩家与实体全部拉进站台。 */
    public static final int DEFAULT_CAPTURE_RADIUS = 48;
    /** 每升降多少次给全体刷新楼层（0 = 不刷新）。 */
    public static final int DEFAULT_FLOOR_REFRESH_EVERY = 2;
    /** 蹲下右键召唤时最少/最多生成的蟒与塔数量。 */
    public static final int DEFAULT_UPGRADE_MIN = 3;
    public static final int DEFAULT_UPGRADE_MAX = 9;
    /** 平台经过有普通实体的楼层时，被吃掉的蟒/塔数量范围。 */
    public static final int DEFAULT_NPC_EAT_MIN = 1;
    public static final int DEFAULT_NPC_EAT_MAX = 2;

    public static final ForgeConfigSpec SPEC;
    public static final ForgeConfigSpec.IntValue DURATION_TICKS;
    public static final ForgeConfigSpec.IntValue COOLDOWN_TICKS;
    public static final ForgeConfigSpec.IntValue DESCENT_INTERVAL_TICKS;
    public static final ForgeConfigSpec.IntValue STARVE_TIMEOUT_TICKS;
    public static final ForgeConfigSpec.IntValue STRAWBERRY_CHANCE;
    public static final ForgeConfigSpec.IntValue NPC_PER_FLOOR;
    public static final ForgeConfigSpec.IntValue CAPTURE_RADIUS;
    public static final ForgeConfigSpec.IntValue FLOOR_REFRESH_EVERY;
    public static final ForgeConfigSpec.IntValue UPGRADE_MIN;
    public static final ForgeConfigSpec.IntValue UPGRADE_MAX;
    public static final ForgeConfigSpec.IntValue NPC_EAT_MIN;
    public static final ForgeConfigSpec.IntValue NPC_EAT_MAX;
    public static final ForgeConfigSpec.BooleanValue ENFORCE_FLOOR_PROTECTION;
    public static final ForgeConfigSpec.BooleanValue ENFORCE_FLOOR_RETURN;
    public static final ForgeConfigSpec.BooleanValue ENFORCE_STARVATION;
    public static final ForgeConfigSpec.BooleanValue AUTO_FEED_MOBS;
    public static final ForgeConfigSpec.BooleanValue REFILL_ON_EACH_FLOOR;

    static {
        ForgeConfigSpec.Builder builder = new ForgeConfigSpec.Builder();
        builder.comment("Restaurant 67 Hunger Station (station module) settings").push("station");

        DURATION_TICKS = builder
                .comment("站台领域持续时间（tick）。默认 7200 = 原 2400 的 3 倍。")
                .defineInRange("durationTicks", DEFAULT_DURATION_TICKS, 20, 72000);
        COOLDOWN_TICKS = builder
                .comment("站台道具冷却（tick）。")
                .defineInRange("cooldownTicks", DEFAULT_COOLDOWN_TICKS, 0, 24000);
        DESCENT_INTERVAL_TICKS = builder
                .comment("食物平台每隔多少 tick 下降一层。")
                .defineInRange("descentIntervalTicks", DEFAULT_DESCENT_INTERVAL_TICKS, 20, 2400);
        CAPTURE_RADIUS = builder
                .comment("入场券拉人半径（格）。使用站台票时，这个范围内的玩家与实体都会被拉进站台。")
                .defineInRange("captureRadius", DEFAULT_CAPTURE_RADIUS, 8, 128);
        NPC_PER_FLOOR = builder
                .comment("每层自动补充的原版生物数量（0 = 关闭）。用于保证站台每层都有人，不会空层。")
                .defineInRange("npcPerFloor", DEFAULT_NPC_PER_FLOOR, 0, 8);
        FLOOR_REFRESH_EVERY = builder
                .comment("每升降多少次给全体被捕获者重新随机分配楼层（0 = 不刷新）。")
                .defineInRange("floorRefreshEvery", DEFAULT_FLOOR_REFRESH_EVERY, 0, 64);
        UPGRADE_MIN = builder
                .comment("蹲下右键召唤蟒/塔时的最少数量。")
                .defineInRange("upgradeCountMin", DEFAULT_UPGRADE_MIN, 1, 9);
        UPGRADE_MAX = builder
                .comment("蹲下右键召唤蟒/塔时的最多数量。")
                .defineInRange("upgradeCountMax", DEFAULT_UPGRADE_MAX, 1, 9);
        NPC_EAT_MIN = builder
                .comment("平台经过有普通实体的楼层时，被吃掉的最少蟒/塔数量。")
                .defineInRange("npcEatMin", DEFAULT_NPC_EAT_MIN, 0, 9);
        NPC_EAT_MAX = builder
                .comment("平台经过有普通实体的楼层时，被吃掉的最多蟒/塔数量。")
                .defineInRange("npcEatMax", DEFAULT_NPC_EAT_MAX, 0, 9);
        STRAWBERRY_CHANCE = builder
                .comment("食物吃空后每格变成草莓塔的百分比（0-100）。第一格必定是草莓塔，其余按此概率。")
                .defineInRange("strawberryChance", DEFAULT_STRAWBERRY_CHANCE, 0, 100);
        STARVE_TIMEOUT_TICKS = builder
                .comment("站台上连续多少 tick 吃不到食物会被处决。")
                .defineInRange("starveTimeoutTicks", DEFAULT_STARVE_TIMEOUT_TICKS, 200, 24000);
        ENFORCE_FLOOR_PROTECTION = builder
                .comment("是否禁止越层放置/破坏方块（只能动自己楼层的方块）。")
                .define("enforceFloorProtection", true);
        ENFORCE_FLOOR_RETURN = builder
                .comment("是否把跑到别人楼层的玩家/实体传回自己楼层（奇异法术拥有者除外）。")
                .define("enforceFloorReturn", true);
        ENFORCE_STARVATION = builder
                .comment("是否启用长时间不进食处决。")
                .define("enforceStarvation", true);
        AUTO_FEED_MOBS = builder
                .comment("非玩家实体是否在平台到达本层时自动取走一份食物。")
                .define("autoFeedMobs", true);
        REFILL_ON_EACH_FLOOR = builder
                .comment("平台每到达一层是否都把九格食物补满（默认 false：一轮 12 层只补一次，")
                .comment("保持「上层先吃、下层吃剩」；开启后每层都是满的 3×3）。")
                .define("refillOnEachFloor", false);

        builder.pop();
        SPEC = builder.build();
    }

    private StationConfig() {
    }

    /** 读持续时间（配置未加载时退回默认值）。 */
    public static long durationTicks() {
        try {
            return Math.max(20, DURATION_TICKS.get());
        } catch (RuntimeException e) {
            return DEFAULT_DURATION_TICKS;
        }
    }

    /** 读冷却（配置未加载时退回默认值）。 */
    public static int cooldownTicks() {
        try {
            return Math.max(0, COOLDOWN_TICKS.get());
        } catch (RuntimeException e) {
            return DEFAULT_COOLDOWN_TICKS;
        }
    }

    /** 读平台下降间隔。 */
    public static long descentIntervalTicks() {
        try {
            return Math.max(20, DESCENT_INTERVAL_TICKS.get());
        } catch (RuntimeException e) {
            return DEFAULT_DESCENT_INTERVAL_TICKS;
        }
    }

    /** 读饥饿致死时限。 */
    public static long starveTimeoutTicks() {
        try {
            return Math.max(200, STARVE_TIMEOUT_TICKS.get());
        } catch (RuntimeException e) {
            return DEFAULT_STARVE_TIMEOUT_TICKS;
        }
    }

    /** 入场券拉人半径。 */
    public static double captureRadius() {
        try {
            return Math.max(8, CAPTURE_RADIUS.get());
        } catch (RuntimeException e) {
            return DEFAULT_CAPTURE_RADIUS;
        }
    }

    /** 每层补充的原版生物数量。 */
    public static int npcPerFloor() {
        try {
            return Math.max(0, NPC_PER_FLOOR.get());
        } catch (RuntimeException e) {
            return DEFAULT_NPC_PER_FLOOR;
        }
    }

    /** 每升降多少次刷新楼层（0 = 不刷新）。 */
    public static int floorRefreshEvery() {
        try {
            return Math.max(0, FLOOR_REFRESH_EVERY.get());
        } catch (RuntimeException e) {
            return DEFAULT_FLOOR_REFRESH_EVERY;
        }
    }

    /** 召唤数量区间（min, max），保证 min <= max。 */
    public static int upgradeCountMin() {
        try {
            return Math.max(1, Math.min(UPGRADE_MIN.get(), UPGRADE_MAX.get()));
        } catch (RuntimeException e) {
            return DEFAULT_UPGRADE_MIN;
        }
    }

    public static int upgradeCountMax() {
        try {
            return Math.max(upgradeCountMin(), UPGRADE_MAX.get());
        } catch (RuntimeException e) {
            return DEFAULT_UPGRADE_MAX;
        }
    }

    /** 普通实体每层吃掉的数量区间（min, max）。 */
    public static int npcEatMin() {
        try {
            return Math.max(0, Math.min(NPC_EAT_MIN.get(), NPC_EAT_MAX.get()));
        } catch (RuntimeException e) {
            return DEFAULT_NPC_EAT_MIN;
        }
    }

    public static int npcEatMax() {
        try {
            return Math.max(npcEatMin(), NPC_EAT_MAX.get());
        } catch (RuntimeException e) {
            return DEFAULT_NPC_EAT_MAX;
        }
    }

    /** 读草莓塔出现概率（0.0~1.0），配置异常时兜底 0.3。 */
    public static float strawberryChance() {
        try {
            return Math.max(0, Math.min(100, STRAWBERRY_CHANCE.get())) / 100.0F;
        } catch (RuntimeException e) {
            return DEFAULT_STRAWBERRY_CHANCE / 100.0F;
        }
    }

    /** 布尔读取兜底（配置未加载时按 true 处理，保证机制生效）。 */
    private static boolean bool(ForgeConfigSpec.BooleanValue value, boolean fallback) {
        try {
            return value.get();
        } catch (RuntimeException e) {
            return fallback;
        }
    }

    public static boolean enforceFloorProtection() {
        return bool(ENFORCE_FLOOR_PROTECTION, true);
    }

    public static boolean enforceFloorReturn() {
        return bool(ENFORCE_FLOOR_RETURN, true);
    }

    public static boolean enforceStarvation() {
        return bool(ENFORCE_STARVATION, true);
    }

    public static boolean autoFeedMobs() {
        return bool(AUTO_FEED_MOBS, true);
    }

    public static boolean refillOnEachFloor() {
        return bool(REFILL_ON_EACH_FLOOR, false);
    }
}
