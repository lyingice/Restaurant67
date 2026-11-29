package com.restaurant67.neoforge.station.client;

/**
 * 客户端站台状态缓存：由 {@code StationSyncPacket} 更新，
 * 供 HUD 与 sorcery GUI 的站台专属选项条件显示读取。
 */
public final class ClientStationCache {

    private static boolean inStation;
    private static int floor;
    private static int floors;
    private static int platformFloor;
    private static int foodCount;
    private static long endTick;

    private ClientStationCache() {
    }

    public static void accept(boolean in, int f, int fs, int pf, int fc, long end) {
        inStation = in;
        floor = f;
        floors = fs;
        platformFloor = pf;
        foodCount = fc;
        endTick = end;
    }

    public static boolean isInStation() {
        return inStation;
    }

    public static int getFloor() {
        return floor;
    }

    public static int getFloors() {
        return floors;
    }

    public static int getPlatformFloor() {
        return platformFloor;
    }

    public static int getFoodCount() {
        return foodCount;
    }

    public static long getEndTick() {
        return endTick;
    }
}
