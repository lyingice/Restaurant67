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
 *   <li><b>强度 strength</b> = 完整度 × (开放式 ? 1.25 : 1.0)；半径只代表覆盖范围，不计入强度；</li>
 *   <li>两个球重叠时，强度高的一方获得压制：被压制方的必中失效，且完整度衰减更快；</li>
 *   <li>完整度归零 = 领域崩坏，立即吃对方一次必中（由各模块自行处理崩坏后果）。</li>
 * </ul>
 */
public final class DomainClash {

    /** 开放式领域对抗封闭式时的强度倍率（x1.25）。 */
    public static final double OPEN_VS_CLOSED_BONUS = 1.25D;

    /**
     * 势均力敌判定带：双方强度差距在这个比例之内就算「对等」，
     * 此时双方必中互相抵消——谁都打不中，对应原作两个领域对撞时的僵持。
     */
    public static final double MUTUAL_BAND = 0.15D;

    /** 一次领域对撞的判定结果。 */
    public enum Clash {
        /** 没有重叠的对手，必中正常生效。 */
        NONE,
        /** 我更强：我的必中生效，对方被压制。 */
        DOMINANT,
        /** 我更弱：我的必中被压制。 */
        SUPPRESSED,
        /** 势均力敌：双方必中互相抵消，两个领域都打不出必中。 */
        MUTUAL
    }

    /** 单个领域在当前时刻的对抗快照。 */
    public record Snapshot(UUID owner, double cx, double cy, double cz,
                           double radius, double integrity, boolean open) {

        /**
         * 对抗强度 = 完整度 × 开放系数。
         *
         * <p><b>刻意不含半径</b>：开放式领域的半径本来就是封闭式的 2 倍
         * （{@code OPEN_RADIUS = CLOSED_RADIUS * 2}），若再把半径乘进强度，
         * 开放式就会白得 2 倍强度，叠上 1.25 系数变成 2.5 倍，与「开放式优势 1.25」的设计冲突。
         * 半径只代表覆盖范围与影响人数，不代表对抗强弱。
         */
        public double strength() {
            return Math.max(0.0D, integrity) * (open ? OPEN_VS_CLOSED_BONUS : 1.0D);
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
        // 语义：必中此刻不生效（既包括被压制，也包括势均力敌互相抵消）
        return !isSureHitActive(level, owner);
    }

    /**
     * 判定该领域当前的对撞结果。
     *
     * <p>与更强领域重叠 → 被压制；与更弱领域重叠 → 压制；两者强度相近 → 互相抵消。
     */
    public static Clash resolve(ServerLevel level, UUID owner) {
        List<Snapshot> all = collect(level);
        Snapshot me = null;
        for (Snapshot s : all) {
            if (s.owner().equals(owner)) {
                me = s;
                break;
            }
        }
        if (me == null) {
            return Clash.NONE;
        }
        Snapshot strongest = null;
        double best = 0.0D;
        for (Snapshot other : all) {
            if (other.owner().equals(owner) || !overlaps(me, other)) {
                continue;
            }
            double value = other.strength();
            if (strongest == null || value > best) {
                best = value;
                strongest = other;
            }
        }
        if (strongest == null) {
            return Clash.NONE;
        }
        double mine = me.strength();
        if (best > mine * (1.0D + MUTUAL_BAND)) {
            return Clash.SUPPRESSED;
        }
        if (mine > best * (1.0D + MUTUAL_BAND)) {
            return Clash.DOMINANT;
        }
        return Clash.MUTUAL;
    }

    /**
     * 该领域的必中此刻是否真的打得出去。
     *
     * <p>被压制（SUPPRESSED）和势均力敌（MUTUAL）都不生效——后者正是「术式互相抵消」。
     */
    public static boolean isSureHitActive(ServerLevel level, UUID owner) {
        Clash result = resolve(level, owner);
        return result == Clash.NONE || result == Clash.DOMINANT;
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
                Clash result = resolve(level, s.owner());
                int percent = (int) Math.round(Math.max(0.0D, Math.min(1.0D, s.integrity())) * 100.0D);
                String key = switch (result) {
                    case SUPPRESSED -> "message.restaurant67.clash.hud_suppressed";
                    case MUTUAL -> "message.restaurant67.clash.hud_mutual";
                    case DOMINANT -> "message.restaurant67.clash.hud_dominant";
                    default -> "message.restaurant67.clash.hud";
                };
                player.displayClientMessage(
                        net.minecraft.network.chat.Component.translatable(key, percent), true);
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
