package com.restaurant67.neoforge;

import net.minecraft.world.level.block.Block;

/**
 * 67结界方块：默认满格碰撞即封锁；不可破坏由注册属性 strength(-1, ...) 保证。
 */
public class DomainBarrierBlock extends Block {

    public DomainBarrierBlock(Properties properties) {
        super(properties);
    }
}
