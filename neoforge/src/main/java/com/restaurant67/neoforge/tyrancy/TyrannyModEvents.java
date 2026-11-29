package com.restaurant67.neoforge.tyrancy;

import com.restaurant67.common.R67Constants;
import com.restaurant67.neoforge.R67Tabs;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;

/**
 * 横行霸道 MOD 总线事件：把本模块物品追加进既有创造页签（不改 R67Tabs 本体）。
 */
@EventBusSubscriber(modid = R67Constants.MOD_ID, bus = EventBusSubscriber.Bus.MOD)
public final class TyrannyModEvents {

    @SubscribeEvent
    public static void onBuildTab(BuildCreativeModeTabContentsEvent event) {
        if (event.getTabKey().location().equals(R67Tabs.RESTAURANT67.getId())) {
            event.accept(TyrannyRegistry.TYRANNY_TALISMAN.get());
        }
    }

    private TyrannyModEvents() {
    }
}
