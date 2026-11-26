package com.restaurant67.forge;

import com.restaurant67.common.R67Constants;
import net.minecraft.world.effect.MobEffect;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

/**
 * 效果注册。
 */
public final class R67Effects {

    public static final DeferredRegister<MobEffect> EFFECTS =
            DeferredRegister.create(ForgeRegistries.MOB_EFFECTS, R67Constants.MOD_ID);

    public static final RegistryObject<MobEffect> DINER_67 =
            EFFECTS.register("diner_67", DinerMobEffect::new);

    /** 进石：进食成功的等级标记。 */
    public static final RegistryObject<MobEffect> JINSHI_67 =
            EFFECTS.register("jinshi_67", JinshiMobEffect::new);

    private R67Effects() {
    }
}
