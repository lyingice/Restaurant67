package com.restaurant67.neoforge.station;

import com.restaurant67.neoforge.R67Blocks;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 饥饿站台程序化几何：垂直圆柱塔楼（多层楼板 + 中央竖井）与主世界圆柱标记结界。
 *
 * <p>塔楼生成与清理使用同一套确定性循环，清理时逐格置空气即可完全还原，
 * 不备份原方块（站台维度为虚空，原方块恒为空气）。
 */
public final class StationTower {

    /** 楼层数 N。 */
    public static final int FLOORS = 12;
    /** 层高（格）。 */
    public static final int FLOOR_HEIGHT = 5;
    /** 塔楼外半径（格）。 */
    public static final int OUTER_RADIUS = 7;
    /** 中央竖井孔半径（格），食物平台沿此孔下降。 */
    public static final int HOLE_RADIUS = 3;
    /** 塔楼底部 Y（站台维度）。 */
    public static final int BASE_Y = 64;
    /** 相邻站台区域 X 间距，避免塔楼重叠。 */
    public static final int REGION_SPACING = 64;

    /** 3×3 食物格的相邻格间距（格）。 */
    public static final int CELL_SPACING = 2;
    /** 食物平台厚度（格）；平台顶面与楼层地面齐平，玩家可以直接踩上去。 */
    public static final double PLATFORM_HEIGHT = 0.25D;

    /** 主世界标记结界半径（格）。 */
    public static final int MARKER_RADIUS = 16;
    /** 主世界标记结界高度（格）。 */
    public static final int MARKER_HEIGHT = 8;

    private StationTower() {
    }

    /** 第 floor 层楼板所在 Y。 */
    public static int slabY(int floor) {
        return BASE_Y + floor * FLOOR_HEIGHT;
    }

    /** 第 floor 层站立面 Y（楼板顶面）。 */
    public static int standY(int floor) {
        return slabY(floor) + 1;
    }

    /** 平台实体 Y：顶面与该层地面（楼板顶面）齐平。 */
    public static double platformY(int floor) {
        return standY(floor) - PLATFORM_HEIGHT;
    }

    /** 给定 Y 落在哪一层（层高连续覆盖）；超出塔楼范围返回 -1。 */
    public static int floorAt(double y) {
        for (int f = 0; f < FLOORS; f++) {
            double base = slabY(f);
            if (y >= base && y < base + FLOOR_HEIGHT) {
                return f;
            }
        }
        return -1;
    }

    /** 方块 Y 落在哪一层；超出塔楼范围返回 -1。 */
    public static int floorAtBlock(int y) {
        for (int f = 0; f < FLOORS; f++) {
            int base = slabY(f);
            if (y >= base && y < base + FLOOR_HEIGHT) {
                return f;
            }
        }
        return -1;
    }

    /** 方块是否落在该塔楼范围内（含外墙一圈与顶盖/底部冗余）。 */
    public static boolean insideTower(int baseX, int baseZ, BlockPos pos) {
        long dx = pos.getX() - baseX;
        long dz = pos.getZ() - baseZ;
        long limit = (long) (OUTER_RADIUS + 1) * (OUTER_RADIUS + 1);
        if (dx * dx + dz * dz > limit) {
            return false;
        }
        int y = pos.getY();
        return y >= BASE_Y - 2 && y <= BASE_Y + FLOORS * FLOOR_HEIGHT + 2;
    }

    /** 3×3 食物格第 cell 格的 X 偏移（-2/0/+2）。 */
    public static int cellOffsetX(int cell) {
        return (cell % 3 - 1) * CELL_SPACING;
    }

    /** 3×3 食物格第 cell 格的 Z 偏移（-2/0/+2）。 */
    public static int cellOffsetZ(int cell) {
        return (cell / 3 - 1) * CELL_SPACING;
    }

    /** 生成塔楼：楼板环 + 外墙壳 + 每层海晶灯 + 顶盖。 */
    public static void buildTower(ServerLevel level, int cx, int cz) {
        BlockState floor = Blocks.POLISHED_ANDESITE.defaultBlockState();
        BlockState wall = Blocks.STONE_BRICKS.defaultBlockState();
        BlockState light = Blocks.SEA_LANTERN.defaultBlockState();
        int r = OUTER_RADIUS;
        int hole = HOLE_RADIUS;
        for (int f = 0; f < FLOORS; f++) {
            int sy = slabY(f);
            // 楼板：外圆内孔的环
            for (int dx = -r; dx <= r; dx++) {
                for (int dz = -r; dz <= r; dz++) {
                    int d2 = dx * dx + dz * dz;
                    if (d2 <= r * r && d2 >= hole * hole) {
                        level.setBlock(new BlockPos(cx + dx, sy, cz + dz), floor, Block.UPDATE_ALL);
                    }
                }
            }
            // 外墙壳（厚度 1），高度到上一层楼板之下
            for (int y = sy + 1; y < sy + FLOOR_HEIGHT; y++) {
                for (int dx = -r; dx <= r; dx++) {
                    for (int dz = -r; dz <= r; dz++) {
                        int d2 = dx * dx + dz * dz;
                        if (d2 <= r * r && d2 > (r - 1) * (r - 1)) {
                            level.setBlock(new BlockPos(cx + dx, y, cz + dz), wall, Block.UPDATE_ALL);
                        }
                    }
                }
            }
            // 四向海晶灯嵌入外墙，照亮各层
            int ly = sy + 2;
            level.setBlock(new BlockPos(cx + r, ly, cz), light, Block.UPDATE_ALL);
            level.setBlock(new BlockPos(cx - r, ly, cz), light, Block.UPDATE_ALL);
            level.setBlock(new BlockPos(cx, ly, cz + r), light, Block.UPDATE_ALL);
            level.setBlock(new BlockPos(cx, ly, cz - r), light, Block.UPDATE_ALL);
        }
        // 顶盖（实心圆盘，封顶）
        int roofY = BASE_Y + FLOORS * FLOOR_HEIGHT;
        for (int dx = -r; dx <= r; dx++) {
            for (int dz = -r; dz <= r; dz++) {
                if (dx * dx + dz * dz <= r * r) {
                    level.setBlock(new BlockPos(cx + dx, roofY, cz + dz), wall, Block.UPDATE_ALL);
                }
            }
        }
    }

    /** 清理塔楼：与生成同循环，逐格置空气。 */
    public static void clearTower(ServerLevel level, int cx, int cz) {
        BlockState air = Blocks.AIR.defaultBlockState();
        int r = OUTER_RADIUS;
        for (int f = 0; f < FLOORS; f++) {
            int sy = slabY(f);
            for (int dx = -r; dx <= r; dx++) {
                for (int dz = -r; dz <= r; dz++) {
                    int d2 = dx * dx + dz * dz;
                    if (d2 <= r * r) {
                        for (int y = sy; y < sy + FLOOR_HEIGHT; y++) {
                            level.setBlock(new BlockPos(cx + dx, y, cz + dz), air, Block.UPDATE_ALL);
                        }
                    }
                }
            }
        }
        int roofY = BASE_Y + FLOORS * FLOOR_HEIGHT;
        for (int dx = -r; dx <= r; dx++) {
            for (int dz = -r; dz <= r; dz++) {
                if (dx * dx + dz * dz <= r * r) {
                    level.setBlock(new BlockPos(cx + dx, roofY, cz + dz), air, Block.UPDATE_ALL);
                }
            }
        }
    }

    /** 主世界展开处生成可见圆柱标记结界（复用 67 结界方块）。 */
    public static void buildMarker(ServerLevel level, double cx, double cy, double cz) {
        BlockState marker = R67Blocks.DOMAIN_BARRIER_67.get().defaultBlockState();
        int bx = (int) Math.floor(cx);
        int by = (int) Math.floor(cy);
        int bz = (int) Math.floor(cz);
        int r = MARKER_RADIUS;
        for (int dx = -r; dx <= r; dx++) {
            for (int dz = -r; dz <= r; dz++) {
                int d2 = dx * dx + dz * dz;
                if (d2 <= r * r && d2 > (r - 1) * (r - 1)) {
                    for (int y = by; y < by + MARKER_HEIGHT; y++) {
                        level.setBlock(new BlockPos(bx + dx, y, bz + dz), marker, Block.UPDATE_ALL);
                    }
                }
            }
        }
    }

    /** 清理主世界标记结界。 */
    public static void clearMarker(ServerLevel level, double cx, double cy, double cz) {
        BlockState air = Blocks.AIR.defaultBlockState();
        int bx = (int) Math.floor(cx);
        int by = (int) Math.floor(cy);
        int bz = (int) Math.floor(cz);
        int r = MARKER_RADIUS;
        for (int dx = -r; dx <= r; dx++) {
            for (int dz = -r; dz <= r; dz++) {
                int d2 = dx * dx + dz * dz;
                if (d2 <= r * r && d2 > (r - 1) * (r - 1)) {
                    for (int y = by; y < by + MARKER_HEIGHT; y++) {
                        level.setBlock(new BlockPos(bx + dx, y, bz + dz), air, Block.UPDATE_ALL);
                    }
                }
            }
        }
    }
}
