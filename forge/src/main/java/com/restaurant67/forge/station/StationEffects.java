package com.restaurant67.forge.station;

import com.restaurant67.common.R67Constants;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

/**
 * 饥饿站台模块自带状态效果注册。
 *
 * <p>草莓庇护：吃掉草莓塔后获得，期间站台的饿死判定被跳过（等同短暂续命）。
 */
public final class StationEffects {

    public static final DeferredRegister<MobEffect> EFFECTS =
            DeferredRegister.create(ForgeRegistries.MOB_EFFECTS, R67Constants.MOD_ID);

    /** 草莓庇护：免疫站台饿死判定的倒计时效果。 */
    public static final RegistryObject<MobEffect> STRAWBERRY_GRACE =
            EFFECTS.register("strawberry_grace", StrawberryGraceEffect::new);

    private StationEffects() {
    }

    /** 草莓庇护效果本体：只承载时长，逻辑由 StationManager 判定。 */
    private static final class StrawberryGraceEffect extends MobEffect {
        private StrawberryGraceEffect() {
            // 红棕色，与草莓塔配色一致
            super(MobEffectCategory.BENEFICIAL, 0xC0392B);
        }
    }
}
