package com.restaurant67.neoforge.intestine;

import com.restaurant67.common.R67Constants;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;

/**
 * 肠道维度常量与「规律盘绕」隧道的确定性数学。
 *
 * <p>世界按 {@link #REGION_SIZE}×{@link #REGION_SIZE} 的水平网格划分区域(region)，
 * 每个宿主绑定一个区域。每个区域内沿 X 轴雕刻一条正弦蛇形主隧道：
 * 中心线 z = 128 + 80·sin(2π·lx/128)（一个区域内两个完整 S 弯，形似盘绕肠管），
 * 半径 r = 3 + 2.5·max(0, sin(2π·lx/24))²（周期性膨大，模拟结肠袋）。
 * 隧道高度固定在 {@link #TUNNEL_Y}，其余空间全部实心肠道方块。
 *
 * <p>该函数只依赖世界坐标，不依赖宿主信息，因此世界生成可复现、可缓存。
 */
public final class IntestineDimension {

    /** 肠道维度键：restaurant67:intestine（由 datapack dimension JSON 注册）。 */
    public static final ResourceKey<Level> INTESTINE = ResourceKey.create(
            Registries.DIMENSION, ResourceLocation.fromNamespaceAndPath(R67Constants.MOD_ID, "intestine"));

    /** 比例：主世界 1 格 = 肠道 4 格。 */
    public static final int SCALE = 4;
    /** 单个宿主区域的水平边长（格）。 */
    public static final int REGION_SIZE = 256;
    /** 主隧道中心高度。 */
    public static final int TUNNEL_Y = 64;
    /** 维度最低 Y（与 dimension_type JSON 保持一致）。 */
    public static final int MIN_Y = -256;
    /** 维度总高度（与 dimension_type JSON 保持一致，覆盖主世界 -64~320 ×4）。 */
    public static final int HEIGHT = 1600;

    private IntestineDimension() {
    }

    /** 把区域网格坐标打包成 long 键（高 32 位 rx，低 32 位 rz）。 */
    public static long packRegion(int rx, int rz) {
        return ((long) rx << 32) ^ (rz & 0xFFFFFFFFL);
    }

    public static int regionX(long key) {
        return (int) (key >> 32);
    }

    public static int regionZ(long key) {
        return (int) key;
    }

    /** 隧道中心线的局部 z 坐标（lx 为区域内局部 x，0~255）。 */
    public static double tunnelCenterZ(int lx) {
        return REGION_SIZE / 2.0D + 80.0D * Math.sin(lx * (2.0D * Math.PI) / 128.0D);
    }

    /** 隧道半径：基础 3 格 + 周期性结肠袋状膨大（最大 5.5 格）。 */
    public static double tunnelRadius(int lx) {
        double bulge = Math.max(0.0D, Math.sin(lx * (2.0D * Math.PI) / 24.0D));
        return 3.0D + 2.5D * bulge * bulge;
    }

    /** 世界坐标处是否为肠腔隧道（空气）。只与坐标有关，完全确定性。 */
    public static boolean isTunnel(int worldX, int worldY, int worldZ) {
        int dy = worldY - TUNNEL_Y;
        if (dy < -8 || dy > 8) {
            return false;
        }
        int lx = Math.floorMod(worldX, REGION_SIZE);
        int lz = Math.floorMod(worldZ, REGION_SIZE);
        double dz = lz - tunnelCenterZ(lx);
        double r = tunnelRadius(lx);
        return dy * dy + dz * dz <= r * r;
    }
}
