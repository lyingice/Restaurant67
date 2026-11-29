package com.restaurant67.forge.tyrancy;

import com.restaurant67.common.R67Constants;
import com.restaurant67.forge.R67Tabs;
import net.minecraftforge.event.BuildCreativeModeTabContentsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * 横行霸道 MOD 总线事件：把本模块物品追加进既有创造页签（不改 R67Tabs 本体）。
 */
@Mod.EventBusSubscriber(modid = R67Constants.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD)
public final class TyrannyModEvents {

    @SubscribeEvent
    public static void onBuildTab(BuildCreativeModeTabContentsEvent event) {
        if (event.getTabKey().location().equals(R67Tabs.RESTAURANT67.getKey())) {
            event.accept(TyrannyRegistry.TYRANNY_TALISMAN.get());
        }
    }

    private TyrannyModEvents() {
    }
}
