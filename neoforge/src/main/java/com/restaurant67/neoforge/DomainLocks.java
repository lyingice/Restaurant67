package com.restaurant67.neoforge;

import net.minecraft.server.MinecraftServer;

import java.util.UUID;

/**
 * 跨模块领域互斥：同一玩家同一时间只允许存在一个「领域展开」。
 *
 * <p>各模块只检查自己的领域（owner-keyed），不统一约束的话一个玩家可以同时持有
 * 67餐厅 + 饥饿站台 + 无限手套 + 奇异法术 + 横行霸道，五套必中叠在身上，对抗完全失衡。
 *
 * <p>「简易领域」「落花之情」是防御道具，不算领域展开，不参与互斥。
 * 本类只在各道具「即将 deploy」的分支里调用；模块内部 deploy 不拦，便于自检与内部联动。
 */
public final class DomainLocks {

    private DomainLocks() {
    }

    /** 该玩家是否已有任意一个活跃领域。 */
    public static boolean hasAny(MinecraftServer server, UUID owner) {
        if (server == null || owner == null) {
            return false;
        }
        if (DomainManager.hasActiveGlobal(server, owner)) {
            return true;
        }
        if (com.restaurant67.neoforge.station.StationManager.hasActiveGlobal(server, owner)) {
            return true;
        }
        if (com.restaurant67.neoforge.toilet.ToiletDomainManager.hasActiveGlobal(server, owner)) {
            return true;
        }
        if (com.restaurant67.neoforge.sorcery.SorceryDomainManager.hasActiveGlobal(server, owner)) {
            return true;
        }
        return com.restaurant67.neoforge.tyrancy.TyrannyDomainManager.get(server).hasActive(owner);
    }
}
