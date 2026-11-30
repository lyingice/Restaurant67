package com.restaurant67.neoforge.toilet.client;

import com.restaurant67.neoforge.toilet.ToiletDomainSyncPacket;

import java.util.List;

/**
 * 客户端无限手套领域快照缓存（整体替换）。
 * TODO 渲染美化：据此绘制封闭式结界覆层与领域信息 HUD；当前仅缓存，保证网络链路完整。
 */
public final class ClientToiletCache {

    private static volatile List<ToiletDomainSyncPacket.Entry> entries = List.of();

    private ClientToiletCache() {
    }

    public static void accept(List<ToiletDomainSyncPacket.Entry> list) {
        entries = List.copyOf(list);
    }

    public static List<ToiletDomainSyncPacket.Entry> entries() {
        return entries;
    }
}
