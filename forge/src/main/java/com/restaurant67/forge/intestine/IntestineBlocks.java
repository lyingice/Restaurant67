package com.restaurant67.forge.intestine;

import com.restaurant67.common.R67Constants;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

/**
 * 肠道模块自带方块/物品注册（不触碰共享 R67Blocks/R67Items）。
 */
public final class IntestineBlocks {

    public static final DeferredRegister<Block> BLOCKS =
            DeferredRegister.create(ForgeRegistries.BLOCKS, R67Constants.MOD_ID);
    public static final DeferredRegister<Item> ITEMS =
            DeferredRegister.create(ForgeRegistries.ITEMS, R67Constants.MOD_ID);

    /** 肠道方块：肉质、自发光 10、生存可破坏（破坏会伤到宿主，见 IntestineEvents）。 */
    public static final RegistryObject<Block> INTESTINE_BLOCK = BLOCKS.register(
            "intestine_block",
            () -> new Block(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.COLOR_RED)
                    .strength(0.6F, 3.0F)
                    .lightLevel(state -> 10)
                    .sound(SoundType.SLIME_BLOCK)));

    /** 方块物品形式（创造/指令获取用）。 */
    public static final RegistryObject<Item> INTESTINE_BLOCK_ITEM = ITEMS.register(
            "intestine_block",
            () -> new BlockItem(INTESTINE_BLOCK.get(), new Item.Properties()));

    private IntestineBlocks() {
    }
}
