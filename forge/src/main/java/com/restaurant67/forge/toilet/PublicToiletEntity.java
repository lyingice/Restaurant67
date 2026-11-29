package com.restaurant67.forge.toilet;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;

import java.util.UUID;

/**
 * 公厕实体：被命中者的硬控坐骑。
 * 无物理、无重力、不存档；乘客被固定在马桶圈上（由 ToiletDomainManager 每 tick 强制续骑）。
 * 模型/贴图为占位（白色马桶），造型后续美化。
 */
public class PublicToiletEntity extends Entity {

    /** 马桶圈落座高度（格），与占位模型的桶口一致。 */
    public static final double SEAT_HEIGHT = 0.56D;

    /** 所属领域主人；仅服务端使用。 */
    private UUID domainOwner;

    public PublicToiletEntity(EntityType<?> type, Level level) {
        super(type, level);
        this.noPhysics = true;
        this.setNoGravity(true);
    }

    /** 1.20.1 的 defineSynchedData 无参；本实体无同步字段。 */
    @Override
    protected void defineSynchedData() {
    }

    public void setDomainOwner(UUID domainOwner) {
        this.domainOwner = domainOwner;
    }

    public UUID getDomainOwner() {
        return domainOwner;
    }

    /** 骑乘本实体的生物显示坐姿（弯腿），营造「蹲坑」效果。 */
    @Override
    public boolean shouldRiderSit() {
        return true;
    }

    /** 骑乘定位：把乘客放到马桶圈中心。 */
    @Override
    protected void positionRider(Entity rider, Entity.MoveFunction moveFunction) {
        if (this.hasPassenger(rider)) {
            moveFunction.accept(rider, this.getX(), this.getY() + SEAT_HEIGHT, this.getZ());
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
        return true;
    }

    @Override
    public boolean isPushable() {
        return false;
    }
}
