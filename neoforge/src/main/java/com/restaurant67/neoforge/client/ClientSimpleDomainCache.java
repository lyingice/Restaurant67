package com.restaurant67.neoforge.client;

import com.restaurant67.neoforge.network.SimpleDomainSyncPacket.Ring;

import java.util.List;

/**
 * 客户端简易领域缓存：保存服务器同步的圆心与半径，供粒子圆环渲染读取。
 */
public final class ClientSimpleDomainCache {

    private static List<Ring> rings = List.of();

    private ClientSimpleDomainCache() {
    }

    /** 网络包到达：整体替换列表。 */
    public static void accept(List<Ring> entries) {
        rings = List.copyOf(entries);
    }

    /** 断开连接时清空，避免跨世界残留。 */
    public static void clear() {
        rings = List.of();
    }

    /** 当前同步的简易领域列表（只读）。 */
    public static List<Ring> rings() {
        return rings;
    }
}
