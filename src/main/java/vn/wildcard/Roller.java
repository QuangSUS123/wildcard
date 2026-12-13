package vn.wildcard;

import java.util.*;

/** Bốc thẻ. Không dùng API Minecraft nên test được riêng. */
public final class Roller {
    private Roller() {}

    public static Map<Stat, Double> totals(List<Effect> owned) {
        Map<Stat, Double> m = new EnumMap<>(Stat.class);
        for (Effect e : owned) m.merge(e.stat(), e.value(), Double::sum);
        m.replaceAll(Stat::clamp);
        return m;
    }

    /** Còn tác dụng không (chưa sở hữu nếu độc nhất, chưa chạm giới hạn). */
    static boolean useful(Effect e, List<Effect> owned) {
        if (e.unique()) return !owned.contains(e);
        double now = totals(owned).getOrDefault(e.stat(), 0.0);
        return Math.abs(e.stat().clamp(now + e.value()) - now) > 1e-9;
    }

    static boolean conflicts(Effect buff, Effect debuff) {
        if (buff.stat() == debuff.stat()) return true;
        // Miễn lửa thì "Dễ cháy" vô nghĩa
        return buff.stat() == Stat.FIRE_IMMUNE && debuff.stat() == Stat.FIRE_TAKEN;
    }

    static Rarity rarity(Random rnd, Map<Rarity, Integer> weights) {
        int total = weights.values().stream().mapToInt(Integer::intValue).sum();
        int n = rnd.nextInt(Math.max(1, total));
        for (Rarity r : Rarity.values()) {
            n -= weights.getOrDefault(r, 0);
            if (n < 0) return r;
        }
        return Rarity.COMMON;
    }

    /** usedBuffs: các lợi ích đang có trên bàn, để 3 thẻ không trùng nhau. */
    public static Card roll(Random rnd, List<Effect> owned, Set<Effect> usedBuffs,
                            Map<Rarity, Integer> weights, double hiddenChance) {
        Rarity r = rarity(rnd, weights);
        List<Effect> buffs = new ArrayList<>();
        // Hết lợi ích ở độ hiếm này thì hạ dần xuống
        for (int i = r.ordinal(); i >= 0 && buffs.isEmpty(); i--) {
            r = Rarity.values()[i];
            for (Effect e : Catalog.BUFFS)
                if (e.rarity() == r && !usedBuffs.contains(e) && useful(e, owned)) buffs.add(e);
        }
        if (buffs.isEmpty())
            for (Effect e : Catalog.BUFFS) if (!usedBuffs.contains(e) && !e.unique()) buffs.add(e);
        Effect buff = buffs.get(rnd.nextInt(buffs.size()));
        r = buff.rarity();

        double target = buff.power() * r.ratio;
        List<Effect> pool = new ArrayList<>();
        for (Effect d : Catalog.DEBUFFS)
            if (!conflicts(buff, d) && useful(d, owned)) pool.add(d);
        if (pool.isEmpty())
            for (Effect d : Catalog.DEBUFFS) if (!conflicts(buff, d)) pool.add(d);
        // Lấy ngẫu nhiên trong những bất lợi có sức mạnh gần mức mục tiêu (±30%)
        List<Effect> near = pool.stream()
                .filter(d -> Math.abs(d.power() - target) <= target * 0.30).toList();
        if (near.isEmpty())
            near = pool.stream()
                    .sorted(Comparator.comparingDouble(d -> Math.abs(d.power() - target)))
                    .limit(3).toList();
        Effect debuff = near.get(rnd.nextInt(near.size()));
        boolean hidden = r.ordinal() >= Rarity.RARE.ordinal() && rnd.nextDouble() < hiddenChance;
        return new Card(r, buff, debuff, hidden);
    }
}
