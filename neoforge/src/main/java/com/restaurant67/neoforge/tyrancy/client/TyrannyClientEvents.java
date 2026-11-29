package com.restaurant67.neoforge.tyrancy.client;

import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;

/**
 * 横行霸道客户端视角处理（仅客户端加载：由 TyrannyViewPacket 经 FMLEnvironment 判定调用）。
 *
 * <p>收包后把相机绑到宿主实体并切换第一/第三人称；entityId=-1 还原相机为自己。
 * TODO(相机细节)：宿主实体尚未同步到客户端时（跨维度追踪延迟）本包暂不生效，
 * 后续可加延迟重试或服务端补包。
 */
public final class TyrannyClientEvents {

    private TyrannyClientEvents() {
    }

    /** 处理视角包：绑定/还原相机与视角。 */
    public static void handleView(int entityId, int perspective) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) {
            return;
        }
        if (entityId < 0) {
            // 还原相机为自己
            mc.setCameraEntity(mc.player);
            mc.options.setCameraType(CameraType.FIRST_PERSON);
            return;
        }
        Entity host = mc.level.getEntity(entityId);
        if (host == null) {
            return;
        }
        mc.setCameraEntity(host);
        mc.options.setCameraType(perspective == 1
                ? CameraType.THIRD_PERSON_BACK : CameraType.FIRST_PERSON);
    }
}
