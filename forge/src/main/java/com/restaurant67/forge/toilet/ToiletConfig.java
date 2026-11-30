package com.restaurant67.forge.toilet;

import net.minecraftforge.common.ForgeConfigSpec;

/**
 * 无限手套模块自带配置（不改共享 R67Config）。
 *
 * <p>由 {@link ToiletModule#register} 在模组构造阶段注册为 SERVER 配置，与共享 COMMON 配置互不冲突。
 * 全部数值既可用配置文件调，也可被命令/测试覆盖；读取端均带兜底，配置未加载时退回默认值。
 *
 * <p>模组包名与类名仍沿用 toilet（历史原因，跨文件引用多，不改包路径），
 * 但显示名与机制已整体改为「无限手套」。
 */
public final class ToiletConfig {

    /** 默认领域持续时间（tick）：1200 = 60 秒。 */
    public static final int DEFAULT_DURATION_TICKS = 1200;
    /** 默认领域基础半径（格）；开放式（蹲下右键）在此基础上 ×2。 */
    public static final int DEFAULT_BASE_RADIUS = 12;
    /** 默认道具冷却（tick）：1200 = 60 秒。 */
    public static final int DEFAULT_COOLDOWN_TICKS = 1200;
    /** 默认打响指结算间隔（tick）：40 = 2 秒结算一次。 */
    public static final int DEFAULT_SNAP_INTERVAL_TICKS = 40;
    /** 默认单次结算对单个目标的抹去概率（百分比）：30%。 */
    public static final int DEFAULT_SNAP_KILL_CHANCE = 30;
    /** 默认「灭建国人脸识别」失败概率（百分比）：25%。 */
    public static final int DEFAULT_FACE_FAIL_CHANCE = 25;
    /** 默认人脸识别失败后的额外锁定（tick）：1600 = 80 秒。 */
    public static final int DEFAULT_FACE_LOCKOUT_TICKS = 1600;

    public static final ForgeConfigSpec SPEC;
    public static final ForgeConfigSpec.IntValue DURATION_TICKS;
    public static final ForgeConfigSpec.IntValue BASE_RADIUS;
    public static final ForgeConfigSpec.IntValue COOLDOWN_TICKS;
    public static final ForgeConfigSpec.IntValue SNAP_INTERVAL_TICKS;
    public static final ForgeConfigSpec.IntValue SNAP_KILL_CHANCE;
    public static final ForgeConfigSpec.IntValue FACE_FAIL_CHANCE;
    public static final ForgeConfigSpec.IntValue FACE_LOCKOUT_TICKS;
    public static final ForgeConfigSpec.BooleanValue AFFECT_PLAYERS;

    static {
        ForgeConfigSpec.Builder builder = new ForgeConfigSpec.Builder();
        builder.comment("Restaurant 67 Infinity Gauntlet (toilet module) settings").push("gauntlet");

        DURATION_TICKS = builder
                .comment("领域持续时间（tick）。默认 1200 = 60 秒。")
                .defineInRange("durationTicks", DEFAULT_DURATION_TICKS, 20, 72000);
        BASE_RADIUS = builder
                .comment("领域基础半径（格）。开放式领域（蹲下右键）在基础半径上 ×2。")
                .defineInRange("baseRadius", DEFAULT_BASE_RADIUS, 2, 64);
        COOLDOWN_TICKS = builder
                .comment("无限手套冷却（tick）。展开领域与手动打响指共用。")
                .defineInRange("cooldownTicks", DEFAULT_COOLDOWN_TICKS, 0, 24000);
        SNAP_INTERVAL_TICKS = builder
                .comment("自动打响指的结算间隔（tick）。默认 40 = 每 2 秒结算一次。")
                .defineInRange("snapIntervalTicks", DEFAULT_SNAP_INTERVAL_TICKS, 5, 1200);
        SNAP_KILL_CHANCE = builder
                .comment("每次结算对领域内单个目标的抹去概率（%）。0 = 永不生效，100 = 必杀。")
                .defineInRange("snapKillChance", DEFAULT_SNAP_KILL_CHANCE, 0, 100);
        FACE_FAIL_CHANCE = builder
                .comment("「灭建国人脸识别」失败概率（%）。失败则本次术式不生效并锁定手套。0 = 关闭人脸识别。")
                .defineInRange("faceRecognitionFailChance", DEFAULT_FACE_FAIL_CHANCE, 0, 100);
        FACE_LOCKOUT_TICKS = builder
                .comment("人脸识别失败后追加的锁定冷却（tick）。默认 1600 = 80 秒。")
                .defineInRange("faceRecognitionLockoutTicks", DEFAULT_FACE_LOCKOUT_TICKS, 0, 24000);
        AFFECT_PLAYERS = builder
                .comment("领域内的玩家是否也会被抹去（默认 true：无限手套一视同仁）。")
                .define("affectPlayers", true);

        builder.pop();
        SPEC = builder.build();
    }

    private ToiletConfig() {
    }

    /** 读领域持续时间。 */
    public static long durationTicks() {
        try {
            return Math.max(20, DURATION_TICKS.get());
        } catch (RuntimeException e) {
            return DEFAULT_DURATION_TICKS;
        }
    }

    /** 读领域基础半径。 */
    public static int baseRadius() {
        try {
            return Math.max(2, BASE_RADIUS.get());
        } catch (RuntimeException e) {
            return DEFAULT_BASE_RADIUS;
        }
    }

    /** 读道具冷却。 */
    public static int cooldownTicks() {
        try {
            return Math.max(0, COOLDOWN_TICKS.get());
        } catch (RuntimeException e) {
            return DEFAULT_COOLDOWN_TICKS;
        }
    }

    /** 读打响指结算间隔。 */
    public static int snapIntervalTicks() {
        try {
            return Math.max(5, SNAP_INTERVAL_TICKS.get());
        } catch (RuntimeException e) {
            return DEFAULT_SNAP_INTERVAL_TICKS;
        }
    }

    /** 读单目标抹去概率（%）。 */
    public static int snapKillChance() {
        try {
            return Math.max(0, Math.min(100, SNAP_KILL_CHANCE.get()));
        } catch (RuntimeException e) {
            return DEFAULT_SNAP_KILL_CHANCE;
        }
    }

    /** 读人脸识别失败概率（%）。 */
    public static int faceRecognitionFailChance() {
        try {
            return Math.max(0, Math.min(100, FACE_FAIL_CHANCE.get()));
        } catch (RuntimeException e) {
            return DEFAULT_FACE_FAIL_CHANCE;
        }
    }

    /** 读人脸识别失败后的锁定冷却。 */
    public static int faceRecognitionLockoutTicks() {
        try {
            return Math.max(0, FACE_LOCKOUT_TICKS.get());
        } catch (RuntimeException e) {
            return DEFAULT_FACE_LOCKOUT_TICKS;
        }
    }

    /** 读「是否波及玩家」。 */
    public static boolean affectPlayers() {
        try {
            return AFFECT_PLAYERS.get();
        } catch (RuntimeException e) {
            return true;
        }
    }
}
