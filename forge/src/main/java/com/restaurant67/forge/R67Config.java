package com.restaurant67.forge;

import com.restaurant67.common.R67Constants;
import net.minecraftforge.common.ForgeConfigSpec;

/**
 * COMMON 配置：领域范围、时长、冷却与豁免策略。
 */
public final class R67Config {

    public static final ForgeConfigSpec SPEC;
    public static final ForgeConfigSpec.IntValue RADIUS;
    public static final ForgeConfigSpec.IntValue DURATION_TICKS;
    public static final ForgeConfigSpec.IntValue COOLDOWN_TICKS;
    public static final ForgeConfigSpec.IntValue MAX_ACTIVE;
    public static final ForgeConfigSpec.BooleanValue AFFECT_PLAYERS;
    public static final ForgeConfigSpec.BooleanValue OWNER_IMMUNE;
    public static final ForgeConfigSpec.BooleanValue USE_TAG_WHITELIST;
    public static final ForgeConfigSpec.BooleanValue BARRIER_BREAKABLE_CREATIVE;
    public static final ForgeConfigSpec.IntValue FALLING_BLOSSOM_CHANCE;

    static {
        ForgeConfigSpec.Builder builder = new ForgeConfigSpec.Builder();
        builder.comment("Restaurant 67 domain settings").push("restaurant67");

        RADIUS = builder
                .comment("Domain radius in blocks (spherical).")
                .defineInRange("radius", R67Constants.DEFAULT_RADIUS, 4, 64);
        DURATION_TICKS = builder
                .comment("Domain duration in ticks.")
                .defineInRange("durationTicks", R67Constants.DEFAULT_DURATION_TICKS, 20, 12000);
        COOLDOWN_TICKS = builder
                .comment("Item cooldown in ticks applied when the domain collapses.")
                .defineInRange("cooldownTicks", R67Constants.DEFAULT_COOLDOWN_TICKS, 0, 12000);
        MAX_ACTIVE = builder
                .comment("Safety cap of active domains per dimension. Each player is limited to 1 by owner key.")
                .defineInRange("maxActive", R67Constants.DEFAULT_MAX_ACTIVE, 1, 64);
        AFFECT_PLAYERS = builder
                .comment("领域内玩家是否也会被捕获（坐上餐桌并被迫进食）。")
                .define("affectPlayers", true);
        OWNER_IMMUNE = builder
                .comment("领域主人是否免疫控制（默认 true：使用者自己不上桌）。")
                .define("ownerImmune", true);
        USE_TAG_WHITELIST = builder
                .comment("If true, only entities in restaurant67:domain_controllable are controlled.")
                .define("useTagWhitelist", false);
        BARRIER_BREAKABLE_CREATIVE = builder
                .comment("创造模式玩家是否可以破坏领域结界方块。")
                .define("barrierBreakableCreative", true);
        FALLING_BLOSSOM_CHANCE = builder
                .comment("落花之情每次减免必中的概率（%）。原作里它是「大幅削减」而非完全中和，"
                        + "所以不再百分百免疫；0 = 完全失效，100 = 恢复成必免。")
                .defineInRange("fallingBlossomChance", 65, 0, 100);

        builder.pop();
        SPEC = builder.build();
    }

    /** 落花之情的减免概率（0.0~1.0）；配置异常时兜底 0.65。 */
    public static float fallingBlossomChance() {
        try {
            return Math.max(0, Math.min(100, FALLING_BLOSSOM_CHANCE.get())) / 100.0F;
        } catch (RuntimeException e) {
            return 0.65F;
        }
    }

    private R67Config() {
    }
}
