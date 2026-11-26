package com.restaurant67.neoforge;

import com.restaurant67.neoforge.client.ClientSitDetector;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import net.neoforged.fml.loading.FMLEnvironment;

/**
 * 67餐桌展示实体：桌+椅模型，无碰撞、无重力、不可交互，不写入存档。
 * 餐桌跟随领域生命周期，由 {@link DomainManager} 生成与清理。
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

    public Table67Entity(EntityType<?> type, Level level) {
        super(type, level);
        this.noPhysics = true;
        this.setNoGravity(true);
    }

    /** 1.21.1 的 defineSynchedData 接收 Builder，通过 builder.define 声明同步字段。 */
    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(DATA_SCALE, 1.0F);
    }

    public void setTableScale(float scale) {
        this.entityData.set(DATA_SCALE, scale);
    }

    public float getTableScale() {
        return this.entityData.get(DATA_SCALE);
    }

    /**
     * 骑乘定位：把乘客放到按模型缩放换算后的椅面中心。
     * 1.21.1 原版默认按实体碰撞箱的 PASSENGER 附着点（高度 1.0）定位，不会随餐桌缩放变化，
     * 覆写后服务端与客户端每 tick 的落座高度都与 DomainManager 的锚点一致。
     * 1.21.1 无 shouldRiderSit：渲染端 riding=isPassenger()，骑乘即自动弯腿坐姿。
     */
    @Override
    protected void positionRider(Entity rider, Entity.MoveFunction moveFunction) {
        if (this.hasPassenger(rider)) {
            double factor;
            if (this.level().isClientSide) {
                // 客户端按实际渲染模型判定，并对该乘客类型首次上报；
                // FMLEnvironment.dist 保证专用服务器不会执行、也不会加载 ClientSitDetector
                boolean sit = FMLEnvironment.dist.isClient()
                        && ClientSitDetector.detectAndReport(rider);
                factor = seatFactorFor(sit);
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
        return false;
    }

    @Override
    public boolean isPushable() {
        return false;
    }
}
