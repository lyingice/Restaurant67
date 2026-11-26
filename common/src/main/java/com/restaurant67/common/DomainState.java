package com.restaurant67.common;

import java.util.UUID;

/**
 * 一个正在营业的「67餐厅」领域的纯数据快照（与加载器无关）。
 * 坐标用 double、维度用字符串表示，由各加载器层负责与 MC 类型互转。
 */
public final class DomainState {
    public final UUID owner;
    public final String dimension;
    public final double cx;
    public final double cy;
    public final double cz;
    public final int radius;
    public final long startTick;
    public final long endTick;
    /** 是否为开放式领域：范围为普通领域的两倍，且不生成结界。 */
    public final boolean open;

    public DomainState(UUID owner, String dimension, double cx, double cy, double cz,
                       int radius, long startTick, long endTick, boolean open) {
        this.owner = owner;
        this.dimension = dimension;
        this.cx = cx;
        this.cy = cy;
        this.cz = cz;
        this.radius = radius;
        this.startTick = startTick;
        this.endTick = endTick;
        this.open = open;
    }

    /** 兼容 MVP1 旧调用：未显式指定时按封闭领域处理。 */
    public DomainState(UUID owner, String dimension, double cx, double cy, double cz,
                       int radius, long startTick, long endTick) {
        this(owner, dimension, cx, cy, cz, radius, startTick, endTick, false);
    }

    /** 球形范围判定：目标点是否在领域内。 */
    public boolean isInside(double x, double y, double z) {
        double dx = x - cx;
        double dy = y - cy;
        double dz = z - cz;
        double r = radius;
        return dx * dx + dy * dy + dz * dz <= r * r;
    }

    /** 是否已到营业时间（到期即溃散）。 */
    public boolean isExpired(long gameTime) {
        return gameTime >= endTick;
    }

    public long remainingTicks(long gameTime) {
        return Math.max(0L, endTick - gameTime);
    }
}
