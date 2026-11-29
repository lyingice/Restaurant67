package com.restaurant67.neoforge.station;

import net.minecraft.world.entity.Entity;

/**
 * 楼层限制的「例外判定」扩展点（需求 3）。
 *
 * <p>默认所有实体都不允许自由换层；奇异法术的拥有者应当可以自由换层，
 * 但本模块严禁 import 其它模块子包，因此这里只留一个可注册的判定接口。
 *
 * <p>TODO(sorcery 联动)：sorcery 模块集成时调用
 * {@code StationFloorPass.setProvider(entity -> SorceryManager.hasSpell(entity))} 即可放开。
 */
public final class StationFloorPass {

    /** 例外判定：返回 true 表示该实体可以自由换层。 */
    @FunctionalInterface
    public interface Provider {
        boolean canChangeFloor(Entity entity);
    }

    private static volatile Provider provider;

    private StationFloorPass() {
    }

    /** 注册例外判定（传 null 取消）。 */
    public static void setProvider(Provider newProvider) {
        provider = newProvider;
    }

    /** 是否允许该实体自由换层。 */
    public static boolean allows(Entity entity) {
        Provider current = provider;
        return current != null && entity != null && current.canChangeFloor(entity);
    }
}
