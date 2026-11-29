package com.restaurant67.forge.sorcery.client;

import com.restaurant67.forge.sorcery.network.SorceryContextPacket;
import net.minecraft.client.Minecraft;

/**
 * 客户端入口：打开或原地刷新法术菜单（仅客户端调用，专用服务器不加载）。
 */
public final class SorceryClientHooks {

    private SorceryClientHooks() {
    }

    public static void openOrRefresh(SorceryContextPacket packet) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.screen instanceof SorceryScreen screen) {
            screen.refreshContext(packet);
        } else {
            minecraft.setScreen(new SorceryScreen(packet));
        }
    }
}
