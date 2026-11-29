package com.restaurant67.forge;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraftforge.eventbus.api.Event;

import java.util.UUID;

/**
 * 结界被破坏事件（#9）。
 *
 * <p>创造模式玩家在 {@code barrierBreakableCreative=true} 时破坏领域结界方块后触发，
 * 供后续机制（如 #25 完整度）扩展使用。领域主人可能已离线，owner 仅记录 UUID。
 */
public class BarrierBreakEvent extends Event {

    private final ServerLevel level;
    private final BlockPos pos;
    private final UUID breaker;
    private final UUID domainOwner;

    public BarrierBreakEvent(ServerLevel level, BlockPos pos, UUID breaker, UUID domainOwner) {
        this.level = level;
        this.pos = pos;
        this.breaker = breaker;
        this.domainOwner = domainOwner;
    }

    public ServerLevel getLevel() {
        return level;
    }

    public BlockPos getPos() {
        return pos;
    }

    /** 破坏者（创造模式玩家）UUID。 */
    public UUID getBreaker() {
        return breaker;
    }

    /** 该结界所属领域主人的 UUID。 */
    public UUID getDomainOwner() {
        return domainOwner;
    }
}
