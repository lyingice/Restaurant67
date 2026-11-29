package com.restaurant67.forge;

import com.restaurant67.forge.client.ClientSitDetector;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;

import java.util.UUID;

/**
 * 67餐桌展示实体：桌+椅模型，无碰撞、无重力，不写入存档。
 * 玩家可右键餐桌主动进食；餐桌跟随领域生命周期，由 {@link DomainManager} 生成与清理。
 */
public class Table67Entity extends Entity {

    /** 无坐姿生物（模型不弯腿）的椅面高度系数。 */
    public static final double SEAT_HEIGHT_FACTOR = 0.55D;
    /** 人形坐姿生物（骑乘弯腿）的落座高度系数。 */
    public static final double SEAT_SIT_FACTOR = 0.20D;

    /** 按是否坐姿选择落座高度系数。 */
    public static double seatFactorFor(boolean sit) {
        return sit ? SEAT_SIT_FACTOR : SEAT_HEIGHT_FACTOR;
    }

    /** 同步到客户端的整体缩放（按被捕获生物体积计算）。 */
    private static final EntityDataAccessor<Float> DATA_SCALE =
            SynchedEntityData.defineId(Table67Entity.class, EntityDataSerializers.FLOAT);

    /** 所属领域主人；仅服务端使用，随餐桌重建重新设置。 */
    private UUID domainOwner;

    public Table67Entity(EntityType<?> type, Level level) {
        super(type, level);
        this.noPhysics = true;
        this.setNoGravity(true);
    }

    /** 1.20.1 的 defineSynchedData 无参。 */
    @Override
    protected void defineSynchedData() {
        this.entityData.define(DATA_SCALE, 1.0F);
    }

    public void setTableScale(float scale) {
        this.entityData.set(DATA_SCALE, scale);
    }

    public float getTableScale() {
        return this.entityData.get(DATA_SCALE);
    }

    /** 设置所属领域主人（服务端生成时写入）。 */
    public void setDomainOwner(UUID domainOwner) {
        this.domainOwner = domainOwner;
    }

    /** 所属领域主人 UUID；可能为 null（客户端或尚未绑定）。 */
    public UUID getDomainOwner() {
        return this.domainOwner;
    }

    /**
     * 玩家右键餐桌：对点击者做一次进食判定（#other）。
     * 客户端返回 SUCCESS 以触发挥手动画，实际判定只在服务端执行。
     */
    @Override
    public InteractionResult interact(Player player, InteractionHand hand) {
        if (this.level().isClientSide) {
            return InteractionResult.SUCCESS;
        }
        if (!(this.level() instanceof ServerLevel level) || !(player instanceof ServerPlayer serverPlayer)) {
            return InteractionResult.PASS;
        }
        return DomainManager.get(level).tryPlayerEat(serverPlayer, this)
                ? InteractionResult.SUCCESS
                : InteractionResult.PASS;
    }

    /**
     * 1.20.1 Forge：骑乘本实体的生物显示坐姿（弯腿）。
     * 实现在 IForgeEntity 默认方法中，默认即 true，这里显式覆写以固定行为。
     */
    @Override
    public boolean shouldRiderSit() {
        return true;
    }

    /**
     * 骑乘定位：把乘客放到按模型缩放换算后的椅面中心。
     * 原版默认按 getPassengersRidingOffset()（固定 0.75）定位，不会随餐桌缩放变化，
     * 覆写后服务端与客户端每 tick 的落座高度都与 DomainManager 的锚点一致。
     */
    @Override
    protected void positionRider(Entity rider, Entity.MoveFunction moveFunction) {
        if (this.hasPassenger(rider)) {
            double factor;
            if (this.level().isClientSide) {
                // 客户端按实际渲染模型判定，并对该乘客类型首次上报；
                // DistExecutor 保证专用服务器不会加载 ClientSitDetector
                Boolean sit = DistExecutor.unsafeCallWhenOn(Dist.CLIENT,
                        () -> () -> ClientSitDetector.detectAndReport(rider));
                factor = seatFactorFor(Boolean.TRUE.equals(sit));
            } else {
                // 服务端用类型级学习结果，未学习时退回标签/启发式
                factor = seatFactorFor(SitLearning.serverSeatFactor(rider));
            }
            moveFunction.accept(rider, this.getX(),
                    this.getY() + factor * this.getTableScale(), this.getZ());
        }
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        // 不持久化
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        // 不持久化
    }

    @Override
    public boolean shouldBeSaved() {
        return false;
    }

    @Override
    public boolean isPickable() {
        // 允许准星命中并右键（玩家主动进食）
        return true;
    }

    @Override
    public boolean isPushable() {
        return false;
    }
}
