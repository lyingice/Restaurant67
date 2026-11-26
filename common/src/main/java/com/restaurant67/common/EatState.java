package com.restaurant67.common;

/**
 * 单个被捕获实体的进食进度（纯 Java，与加载器无关）。
 *
 * <p>被捕获时 level=0、lastEatTick=当前时间、nextEatTick=当前时间+100；
 * 之后每 5 秒判定一次，失败则停止进食并在 15 秒死期到达时被强秒杀。
 */
public final class EatState {
    /** 当前进食等级；每次成功进食 +1，对应「进石」效果等级 amplifier=level-1。 */
    public int level;
    /** 最近一次成功进食的 gameTime；15 秒死期以它为准。 */
    public long lastEatTick;
    /** 下一次进食判定的 gameTime。 */
    public long nextEatTick;
    /** 是否已判定失败；失败后停止进食，等待死期。 */
    public boolean failed;
    /** 是否可坐下进食（仅 Mob）；不可进食者永不刷新 lastEatTick。 */
    public boolean canSit;

    public EatState(int level, long lastEatTick, long nextEatTick, boolean failed, boolean canSit) {
        this.level = level;
        this.lastEatTick = lastEatTick;
        this.nextEatTick = nextEatTick;
        this.failed = failed;
        this.canSit = canSit;
    }
}
