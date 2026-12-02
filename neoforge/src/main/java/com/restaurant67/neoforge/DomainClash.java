package com.restaurant67.neoforge;

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * 领域对撞：多个领域球重叠时，按「领域强度」比较谁压制谁。
 *
 * <p>本模组<b>不复刻咒力系统</b>，领域玩法自成一套：
 * <ul>
 *   <li><b>完整度 integrity</b> = 剩余时间 / 总时长（0~1）。持有者掉血会被扣时间，
 *       所以受伤直接表现为完整度下降——这就是「健康影响领域完整」；</li>
 *   <li><b>强度 strength</b> = 完整度 × 半径 × (开放式 ? 1.25 : 1.0)；</li>
 *   <li>两个球重叠时，强度高的一方获得压制：被压制方的必中失效，且完整度衰减更快；</li>
 *   <li>完整度归零 = 领域崩坏，立即吃对方一次必中（由各模块自行处理崩坏后果）。</li>
 * </ul>
 */
public final class DomainClash {

    /** 开放式领域对抗封闭式时的强度倍率（x1.25）。 */
    public static final double OPEN_VS_CLOSED_BONUS = 1.25D;

    /** 单个领域在当前时刻的对抗快照。 */
    public record Snapshot(UUID owner, double cx, double cy, double cz,
                           double radius, double integrity, boolean open) {

        /** 对抗强度。 */
        public double strength() {
            return Math.max(0.0D, integrity) * Math.max(0.1D, radius)
                    * (open ? OPEN_VS_CLOSED_BONUS : 1.0D);
        }
    }

    /** 给客户端看的自身领域状态。 */
    public record SelfStatus(double integrity, boolean suppressed, long remainingTicks, boolean open) {
    }

    private DomainClash() {
    }

    /** 收集该维度全部活跃领域快照（站台不算领域，不参与对抗）。 */
    public static List<Snapshot> collect(ServerLevel level) {
        List<Snapshot> out = new ArrayList<>();
        DomainManager mgr = DomainManager.get(level);
        for (UUID owner : mgr.activeOwners()) {
            Snapshot s = mgr.snapshot(level, owner);
            if (s != null) {
                out.add(s);
            }
        }
        com.restaurant67.neoforge.toilet.ToiletDomainManager toilet =
                com.restaurant67.neoforge.toilet.ToiletDomainManager.get(level);
        for (UUID owner : toilet.activeOwners()) {
            Snapshot s = toilet.snapshot(level, owner);
            if (s != null) {
                out.add(s);
            }
        }
        com.restaurant67.neoforge.sorcery.SorceryDomainManager sorcery =
                com.restaurant67.neoforge.sorcery.SorceryDomainManager.get(level);
        for (UUID owner : sorcery.activeOwners()) {
            Snapshot s = sorcery.snapshot(level, owner);
            if (s != null) {
                out.add(s);
            }
        }
        com.restaurant67.neoforge.tyrancy.TyrannyDomainManager tyranny =
                com.restaurant67.neoforge.tyrancy.TyrannyDomainManager.get(level);
        for (UUID owner : tyranny.activeOwners()) {
            Snapshot s = tyranny.snapshot(level, owner);
            if (s != null) {
                out.add(s);
            }
        }
        return out;
    }

    /** 两个球是否重叠。 */
    public static boolean overlaps(Snapshot a, Snapshot b) {
        double dx = a.cx() - b.cx();
        double dy = a.cy() - b.cy();
        double dz = a.cz() - b.cz();
        double r = a.radius() + b.radius();
        return dx * dx + dy * dy + dz * dz <= r * r;
    }

    /**
     * 该 owner 的领域是否正被更强的领域压制。
     *
     * <p>用于必中结算前判定：被压制方的必中不生效。
     */
    public static boolean isSuppressed(ServerLevel level, UUID owner) {
        return suppressorOf(level, owner) != null;
    }

    /** 返回压制该 owner 的那个领域快照；没被压制返回 null。 */
    public static Snapshot suppressorOf(ServerLevel level, UUID owner) {
        List<Snapshot> all = collect(level);
        Snapshot me = null;
        for (Snapshot s : all) {
            if (s.owner().equals(owner)) {
                me = s;
                break;
            }
        }
        if (me == null) {
            return null;
        }
        double myStrength = me.strength();
        Snapshot strongest = null;
        double bestStrength = myStrength;
        for (Snapshot other : all) {
            if (other.owner().equals(owner) || !overlaps(me, other)) {
                continue;
            }
            double s = other.strength();
            if (s > bestStrength) {
                bestStrength = s;
                strongest = other;
            }
        }
        return strongest;
    }

    /**
     * 定期把自己的领域完整度推给持有者（行动栏）。
     *
     * <p>完整度 = 剩余时间比例；被更强领域压制时额外提示。
     */
    public static void pushHud(MinecraftServer server) {
        if (server == null || !server.isRunning()) {
            return;
        }
        for (ServerLevel level : server.getAllLevels()) {
            List<Snapshot> list = collect(level);
            for (Snapshot s : list) {
                ServerPlayer player = server.getPlayerList().getPlayer(s.owner());
                if (player == null || player.isDeadOrDying()) {
                    continue;
                }
                boolean suppressed = suppressorOf(level, s.owner()) != null;
                int percent = (int) Math.round(Math.max(0.0D, Math.min(1.0D, s.integrity())) * 100.0D);
                player.displayClientMessage(net.minecraft.network.chat.Component.translatable(
                        suppressed ? "message.restaurant67.clash.hud_suppressed"
                                : "message.restaurant67.clash.hud",
                        percent), true);
            }
        }
    }

    /** 自身领域状态（给 HUD / 行动栏显示用）；没有领域返回 null。 */
    public static SelfStatus selfStatus(ServerLevel level, UUID owner) {
        Snapshot me = null;
        for (Snapshot s : collect(level)) {
            if (s.owner().equals(owner)) {
                me = s;
                break;
            }
        }
        if (me == null) {
            return null;
        }
        boolean suppressed = suppressorOf(level, owner) != null;
        return new SelfStatus(me.integrity(), suppressed, 0L, me.open());
    }
}
