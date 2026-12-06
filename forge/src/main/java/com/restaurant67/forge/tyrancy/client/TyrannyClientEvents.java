package com.restaurant67.forge.tyrancy.client;

import com.restaurant67.common.R67Constants;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * 横行霸道客户端视角处理（仅客户端加载：由 TyrannyViewPacket 经 DistExecutor 调用）。
 *
 * <p>收包后把相机绑到宿主实体并切换第一/第三人称；entityId=-1 还原相机为自己。
 *
 * <p>关键：宿主实体可能还没同步到客户端（跨维度追踪有延迟），此时<b>不能直接丢包</b>——
 * 否则第一次右键看似没反应，要再按一次才生效。这里把请求挂起，接下来 5 秒内每 tick 重试。
 */
@Mod.EventBusSubscriber(modid = R67Constants.MOD_ID, value = Dist.CLIENT)
public final class TyrannyClientEvents {

    /** 等待宿主实体同步的重试窗口（tick），100 = 5 秒。 */
    private static final int RETRY_TICKS = 100;

    private static int pendingEntityId = -1;
    private static int pendingPerspective = 0;
    private static int pendingTicks = 0;

    private TyrannyClientEvents() {
    }

    /** 处理视角包：绑定/还原相机与视角。 */
    public static void handleView(int entityId, int perspective) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) {
            return;
        }
        if (entityId < 0) {
            clearPending();
            mc.setCameraEntity(mc.player);
            mc.options.setCameraType(CameraType.FIRST_PERSON);
            return;
        }
        if (applyView(mc, entityId, perspective)) {
            clearPending();
        } else {
            // 宿主尚未同步：挂起重试，不要丢包
            pendingEntityId = entityId;
            pendingPerspective = perspective;
            pendingTicks = 0;
        }
    }

    /** 尝试把相机绑到宿主；宿主还不在客户端时返回 false。 */
    private static boolean applyView(Minecraft mc, int entityId, int perspective) {
        Entity host = mc.level == null ? null : mc.level.getEntity(entityId);
        if (host == null) {
            return false;
        }
        mc.setCameraEntity(host);
        mc.options.setCameraType(perspective == 1
                ? CameraType.THIRD_PERSON_BACK : CameraType.FIRST_PERSON);
        return true;
    }

    private static void clearPending() {
        pendingEntityId = -1;
        pendingTicks = 0;
    }

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        if (pendingEntityId < 0) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) {
            clearPending();
            return;
        }
        if (++pendingTicks > RETRY_TICKS) {
            clearPending();
            return;
        }
        if (applyView(mc, pendingEntityId, pendingPerspective)) {
            clearPending();
        }
    }
}
