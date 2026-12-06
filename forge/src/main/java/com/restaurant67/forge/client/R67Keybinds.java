package com.restaurant67.forge.client;

import com.mojang.blaze3d.platform.InputConstants;
import com.restaurant67.common.R67Constants;
import com.restaurant67.forge.network.R67Network;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.settings.KeyConflictContext;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.lwjgl.glfw.GLFW;

/**
 * 客户端按键绑定。
 *
 * <p><b>快速收起领域</b>默认右 Alt：按一下把当前玩家的所有领域切到「30 倍完整度下降」，
 * 约 2 秒收完，不用等它自然到期。
 */
@Mod.EventBusSubscriber(modid = R67Constants.MOD_ID, value = Dist.CLIENT)
public final class R67Keybinds {

    /** 快速收起领域（默认右 Alt）。 */
    public static final KeyMapping FAST_CLOSE = new KeyMapping(
            "key.restaurant67.fast_close",
            KeyConflictContext.IN_GAME,
            InputConstants.Type.KEYSYM,
            GLFW.GLFW_KEY_RIGHT_ALT,
            "key.categories.restaurant67");

    private R67Keybinds() {
    }

    /** 每 tick 消费按键点击并通知服务端。 */
    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        while (FAST_CLOSE.consumeClick()) {
            if (Minecraft.getInstance().getConnection() != null) {
                R67Network.sendFastClose();
            }
        }
    }
}
