package com.restaurant67.forge.sorcery;

import com.restaurant67.common.R67Constants;
import com.restaurant67.forge.R67Tabs;
import net.minecraftforge.event.BuildCreativeModeTabContentsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * 奇异法术 MOD 总线事件：把本模块物品追加进既有创造页签（不改 R67Tabs 本体）。
 */
@Mod.EventBusSubscriber(modid = R67Constants.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD)
public final class SorceryModEvents {

    @SubscribeEvent
    public static void onBuildTab(BuildCreativeModeTabContentsEvent event) {
        if (event.getTabKey().location().equals(R67Tabs.RESTAURANT67.getKey())) {
            event.accept(SorceryRegistry.SORCERY_SPELL.get());
        }
    }

    private SorceryModEvents() {
    }
}
