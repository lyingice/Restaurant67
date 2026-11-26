package com.restaurant67.neoforge;

import com.restaurant67.common.R67Constants;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * 声音注册（sounds.json 已包含同名条目）。
 */
public final class R67Sounds {

    public static final DeferredRegister<SoundEvent> SOUNDS =
            DeferredRegister.create(Registries.SOUND_EVENT, R67Constants.MOD_ID);

    public static final DeferredHolder<SoundEvent, SoundEvent> DOMAIN_OPEN = register("domain_open");
    public static final DeferredHolder<SoundEvent, SoundEvent> DOMAIN_CLOSE = register("domain_close");

    private static DeferredHolder<SoundEvent, SoundEvent> register(String name) {
        return SOUNDS.register(name, () -> SoundEvent.createVariableRangeEvent(
                ResourceLocation.fromNamespaceAndPath(R67Constants.MOD_ID, name)));
    }

    private R67Sounds() {
    }
}
