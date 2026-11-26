package com.restaurant67.forge;

import com.restaurant67.common.R67Constants;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

/**
 * 声音注册（sounds.json 已包含同名条目）。
 */
public final class R67Sounds {

    public static final DeferredRegister<SoundEvent> SOUNDS =
            DeferredRegister.create(ForgeRegistries.SOUND_EVENTS, R67Constants.MOD_ID);

    public static final RegistryObject<SoundEvent> DOMAIN_OPEN = register("domain_open");
    public static final RegistryObject<SoundEvent> DOMAIN_CLOSE = register("domain_close");

    private static RegistryObject<SoundEvent> register(String name) {
        return SOUNDS.register(name, () -> SoundEvent.createVariableRangeEvent(
                new ResourceLocation(R67Constants.MOD_ID, name)));
    }

    private R67Sounds() {
    }
}
