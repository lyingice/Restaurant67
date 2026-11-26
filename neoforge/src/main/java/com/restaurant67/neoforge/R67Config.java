package com.restaurant67.neoforge;

import com.restaurant67.common.R67Constants;
import net.neoforged.neoforge.common.ModConfigSpec;

/**
 * COMMON 配置：领域范围、时长、冷却与豁免策略。
 */
public final class R67Config {

    public static final ModConfigSpec SPEC;
    public static final ModConfigSpec.IntValue RADIUS;
    public static final ModConfigSpec.IntValue DURATION_TICKS;
    public static final ModConfigSpec.IntValue COOLDOWN_TICKS;
    public static final ModConfigSpec.IntValue MAX_ACTIVE;
    public static final ModConfigSpec.BooleanValue AFFECT_PLAYERS;
    public static final ModConfigSpec.BooleanValue OWNER_IMMUNE;
    public static final ModConfigSpec.BooleanValue USE_TAG_WHITELIST;

    static {
        ModConfigSpec.Builder builder = new ModConfigSpec.Builder();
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
                .comment("Whether players inside the domain are controlled too.")
                .define("affectPlayers", false);
        OWNER_IMMUNE = builder
                .comment("Whether the domain owner is immune to control.")
                .define("ownerImmune", true);
        USE_TAG_WHITELIST = builder
                .comment("If true, only entities in restaurant67:domain_controllable are controlled.")
                .define("useTagWhitelist", false);

        builder.pop();
        SPEC = builder.build();
    }

    private R67Config() {
    }
}
