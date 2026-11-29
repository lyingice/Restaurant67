package com.restaurant67.neoforge;

import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerStartedEvent;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;

/**
 * DEV 服务端领域自检（仅调试用，默认不执行）。
 *
 * <p>触发：运行目录存在 {@code do-selftest.flag} 时，服务端启动完成后执行一次，
 * 用假玩家（FakePlayer）模拟多人展开各领域，校验状态并输出 {@code [SELFTEST] PASS/FAIL}。
 * 假玩家不在玩家列表中，因此调用一次 {@code tick} 即会走「老板消失」溃散路径，
 * 正好用于验证溃散还原。
 */
@EventBusSubscriber(modid = Restaurant67Mod.MODID)
public final class DevSelfTest {

    private static final Path FLAG = Path.of("do-selftest.flag");

    private DevSelfTest() {
    }

    @SubscribeEvent
    public static void onServerStarted(ServerStartedEvent event) {
        if (!Files.exists(FLAG)) {
            return;
        }
        try {
            run(event.getServer());
        } catch (Throwable t) {
            log("FAIL 自检异常: " + t);
            t.printStackTrace();
        } finally {
            try {
                Files.deleteIfExists(FLAG);
            } catch (Exception ignored) {
                // 忽略
            }
        }
    }

    private static void run(MinecraftServer server) {
        ServerLevel level = server.overworld();
        BlockPos spawn = level.getSharedSpawnPos();
        ServerPlayer a = fake(level, "TestA");
        ServerPlayer b = fake(level, "TestB");
        a.moveTo(spawn.getX() + 0.5D, spawn.getY(), spawn.getZ() + 0.5D, 0.0F, 0.0F);
        b.moveTo(spawn.getX() + 6.5D, spawn.getY(), spawn.getZ() + 0.5D, 0.0F, 0.0F);
        log("=== 多人领域自检开始 (pos=" + spawn + ") ===");

        // ---------- 1. 67餐厅：单人 / 重复 / 多人 ----------
        DomainManager dm = DomainManager.get(level);
        // 先放一只僵尸在 A 身边，deploy 时半径扫描会捕获它
        Mob zombie = EntityType.ZOMBIE.create(level);
        if (zombie == null) {
            log("FAIL 无法生成僵尸，终止");
            return;
        }
        zombie.moveTo(a.getX() + 2.0D, a.getY(), a.getZ(), 0.0F, 0.0F);
        level.addFreshEntity(zombie);
        UUID zombieId = zombie.getUUID();

        check("67餐厅 A 首次展开", dm.deploy(a, level, false), true);
        check("67餐厅 A 重复展开被拒", dm.deploy(a, level, false), false);
        check("67餐厅 B 独立展开(多人并存)", dm.deploy(b, level, false), true);
        check("67餐厅 同时活跃领域数", dm.activeDomains().size(), 2);

        // ---------- 2. 捕获与老板免疫 ----------
        Entity z = level.getEntity(zombieId);
        check("领域内僵尸被冻结(NoAi)", z instanceof Mob m && m.isNoAi(), true);
        check("老板 A 未被送上餐桌(getVehicle)", a.getVehicle(), null);

        // ---------- 3. 简易领域 + 必中中和 ----------
        SimpleDomainManager sdm = SimpleDomainManager.get(level);
        check("简易领域 A 激活", sdm.activate(a), true);
        check("简易领域 A 自身必中被中和", SureHitNeutralizer.isNeutralized(level, a), true);

        // ---------- 4. 其余领域模块展开 ----------
        check("饥饿站台 A 展开",
                com.restaurant67.neoforge.station.StationManager.get(server).deploy(a), true);
        check("扎啤石螺母 A 展开",
                com.restaurant67.neoforge.toilet.ToiletDomainManager.get(level).deploy(a, level, false), true);
        check("奇异法术 B 展开",
                com.restaurant67.neoforge.sorcery.SorceryDomainManager.get(level).deploy(b, false), true);
        check("SealedRegions 已登记封闭球", SealedRegions.hasAny(level), true);

        // ---------- 5. 溃散还原（假玩家不在玩家列表 -> 老板消失溃散） ----------
        dm.tick(server, level);
        Entity after = level.getEntity(zombieId);
        check("67餐厅溃散后僵尸恢复(NoAi=false)",
                !(after instanceof Mob m2) || !m2.isNoAi(), true);

        // ---------- 6. 横行霸道展开 ----------
        // 假玩家在 NeoForge 上无法跨维度传送（changeDimension 会向客户端发关卡信息），
        // 故先移除僵尸并把使用者移到高空（附近无生物）以验证「无宿主仅加速」分支；
        // 真实玩家在有宿主时会正常进入肠道，不受此限制。
        if (after != null && !after.isRemoved()) {
            after.discard();
        }
        a.moveTo(a.getX(), a.getY() + 200.0D, a.getZ(), 0.0F, 0.0F);
        check("横行霸道 A 展开",
                com.restaurant67.neoforge.tyrancy.TyrannyDomainManager.get(level).deploy(a, false), true);

        log("=== 多人领域自检结束 ===");
    }

    private static ServerPlayer fake(ServerLevel level, String name) {
        GameProfile profile = new GameProfile(
                UUID.nameUUIDFromBytes(("Restaurant67Test:" + name).getBytes()), name);
        return FakePlayerFactory.get(level, profile);
    }

    private static void check(String label, Object actual, Object expected) {
        boolean ok = expected == null ? actual == null : expected.equals(actual);
        log((ok ? "PASS " : "FAIL ") + label + " | 实际=" + actual + " 期望=" + expected);
    }

    private static void log(String msg) {
        System.out.println("[SELFTEST] " + msg);
        org.apache.logging.log4j.LogManager.getLogger("Restaurant67SelfTest").info(msg);
    }
}