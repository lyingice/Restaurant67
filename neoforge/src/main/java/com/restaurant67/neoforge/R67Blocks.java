package com.restaurant67.neoforge;

import com.restaurant67.common.R67Constants;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * 方块注册。
 */
public final class R67Blocks {

    public static final DeferredRegister<Block> BLOCKS =
            DeferredRegister.create(Registries.BLOCK, R67Constants.MOD_ID);

    /** 67结界：封闭领域的球形壳，不可破坏、无掉落、默认满格碰撞。 */
    public static final DeferredHolder<Block, DomainBarrierBlock> DOMAIN_BARRIER_67 =
            BLOCKS.register("domain_barrier_67",
                    () -> new DomainBarrierBlock(BlockBehaviour.Properties.of()
                            .mapColor(MapColor.NONE)
                            .strength(-1.0F, 3600000.0F)
                            .noLootTable()
                            .isValidSpawn((state, level, pos, type) -> false)
                            .lightLevel(state -> 15)
                            .sound(SoundType.GLASS)));

    private R67Blocks() {
    }
}
