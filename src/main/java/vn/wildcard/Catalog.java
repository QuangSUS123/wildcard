package vn.wildcard;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static vn.wildcard.Rarity.*;
import static vn.wildcard.Stat.*;

public final class Catalog {
    public static final List<Effect> BUFFS = new ArrayList<>();
    public static final List<Effect> DEBUFFS = new ArrayList<>();
    private static final Map<String, Effect> BY_ID = new HashMap<>();

    static {
        // ===== LỢI ÍCH =====  (id, tên, mô tả, độ hiếm, sức mạnh, chỉ số, giá trị)
        buff("tough", "Da dày", "+1 tim tối đa", COMMON, 10, MAX_HEALTH, 2);
        buff("quick", "Nhanh chân", "+8% tốc độ chạy", COMMON, 10, SPEED, 0.08);
        buff("miner", "Thợ mỏ", "+15% tốc độ đào", COMMON, 10, MINING, 0.15);
        buff("feather", "Chân mèo", "Rơi cao thêm 3 block không mất máu", COMMON, 9, SAFE_FALL, 3);
        buff("scholar", "Ham học", "+20% kinh nghiệm", COMMON, 10, XP, 0.20);
        buff("diet", "Ăn ít no lâu", "-20% tiêu hao đói", COMMON, 9, HUNGER, -0.20);
        buff("lucky", "May mắn", "+1 may mắn", COMMON, 8, LUCK, 1);

        buff("shield", "Kẻ chắn tên", "-30% sát thương tầm xa nhận vào", UNCOMMON, 17, RANGED_TAKEN, -0.30);
        buff("duelist", "Đấu tay đôi", "+15% sát thương cận chiến", UNCOMMON, 19, ATTACK, 0.15);
        buff("archer", "Xạ thủ", "+20% sát thương bắn", UNCOMMON, 17, BOW, 0.20);
        buff("iron", "Giáp ẩn", "+3 giáp", UNCOMMON, 18, ARMOR, 3);
        buff("fireproof", "Chịu nhiệt", "-40% sát thương lửa", UNCOMMON, 16, FIRE_TAKEN, -0.40);
        buff("longarm", "Tay dài", "+1 tầm với", UNCOMMON, 16, REACH, 1);
        unique("owl", "Mắt cú", "Nhìn trong đêm vĩnh viễn", UNCOMMON, 16, NIGHT_VISION);

        buff("vital", "Sinh lực", "+3 tim tối đa", RARE, 29, MAX_HEALTH, 6);
        buff("frenzy", "Cuồng chiến", "+25% tốc độ đánh", RARE, 26, ATTACK_SPEED, 0.25);
        buff("vampire", "Hút máu", "Hồi 8% sát thương gây ra", RARE, 29, LIFESTEAL, 0.08);
        buff("thorn", "Gai nhọn", "Phản 20% sát thương cận chiến", RARE, 25, THORNS, 0.20);
        buff("spring", "Lò xo", "Nhảy cao hơn", RARE, 24, JUMP, 0.15);
        unique("gills", "Mang cá", "Thở dưới nước vĩnh viễn", RARE, 25, WATER_BREATHING);

        buff("titan", "Thép nguội", "-18% mọi sát thương nhận vào", EPIC, 42, DAMAGE_TAKEN, -0.18);
        buff("slayer", "Sát thủ", "+30% sát thương cận chiến", EPIC, 40, ATTACK, 0.30);
        buff("flash", "Tia chớp", "+22% tốc độ chạy", EPIC, 36, SPEED, 0.22);
        unique("lava", "Con của lửa", "Miễn nhiễm lửa và dung nham", EPIC, 42, FIRE_IMMUNE);

        unique("hero", "Hào quang nhân vật chính",
                "Khi sắp chết: bất tử, đứng yên 3 giây rồi hồi 50% máu (hồi chiêu 5 phút)",
                LEGENDARY, 60, SECOND_LIFE);
        buff("giant", "Trái tim khổng lồ", "+6 tim tối đa", LEGENDARY, 58, MAX_HEALTH, 12);
        buff("god", "Thần chiến tranh", "+50% sát thương cận chiến", LEGENDARY, 62, ATTACK, 0.50);

        // ===== THẺ ĐIÊN KHÙNG (v3) =====
        unique("bomb", "Gà đẻ bom",
                "Ngồi xuống để đẻ trứng nổ, không phá block (hồi 20 giây)", RARE, 27, BOMB_EGG);
        unique("punch", "Đấm bay màu",
                "Đấm tay không hất mục tiêu bay thật xa", RARE, 25, SUPER_PUNCH);
        unique("rocket", "Chân lò xo điên",
                "Ngồi 2 giây rồi nhảy để phóng cao 15 block", RARE, 26, SUPER_JUMP);
        unique("magnet", "Nam châm sống",
                "Hút vật phẩm và kinh nghiệm trong 10 block", RARE, 26, MAGNET);
        unique("vein", "Thợ đào dây chuyền",
                "Đào một khối quặng hoặc gỗ là sập cả mạch", RARE, 29, VEIN);
        unique("gift", "Hộp quà trời cho",
                "Cứ 3 phút có một rương đồ ngẫu nhiên rơi xuống", RARE, 28, GIFT);
        unique("thor", "Thần sấm",
                "Đòn cận chiến có 20% gọi sét", EPIC, 40, THUNDER);
        unique("swap", "Hoán đổi hư không",
                "Bắn tên trúng ai thì đổi chỗ với kẻ đó", EPIC, 36, SWAP);
        unique("dogs", "Đội quân cún",
                "Bị đánh thì 3 con sói lao ra trong 20 giây (hồi 30 giây)", EPIC, 40, WOLVES);
        unique("midas", "Bàn tay vàng",
                "Quái bạn hạ có 15% rơi gấp 5 lần đồ", EPIC, 38, GOLDEN);
        unique("superman", "Siêu nhân bay",
                "Giữ ngồi khi đang rơi để lướt đi", EPIC, 39, GLIDE);
        unique("meteor", "Thiên thạch giáng thế",
                "Rơi từ trên cao tạo vụ nổ, bản thân không sao", LEGENDARY, 58, METEOR);
        unique("zawarudo", "Ngưng đọng thời gian",
                "Máu dưới 30%: quái quanh 15 block đứng yên 5 giây (hồi 60 giây)", LEGENDARY, 60, TIME_STOP);
        unique("kaiju", "Hóa khổng lồ",
                "Cứ 5 phút hóa khổng lồ 20 giây: +10 tim, sát thương gấp đôi, không bị hất lùi", LEGENDARY, 58, GIANT_FORM);
        unique("gamble", "Canh bạc tử thần",
                "Mỗi đòn: 3% hạ gục ngay (trừ boss, người), 3% tự mất nửa máu", LEGENDARY, 56, GAMBLE);

        // ===== BẤT LỢI =====  (id, tên, mô tả, sức mạnh, chỉ số, giá trị)
        debuff("nofish", "Dị ứng hải sản", "Bạn không thể ăn cá", 6, NO_FISH, 1, true);
        debuff("unlucky", "Đen đủi", "-1 may mắn", 7, LUCK, -1, false);
        debuff("hungry", "Háu ăn", "+20% tiêu hao đói", 8, HUNGER, 0.20, false);
        debuff("forget", "Đãng trí", "-20% kinh nghiệm", 8, XP, -0.20, false);
        debuff("clumsy", "Chân yếu", "+30% sát thương rơi", 8, FALL_TAKEN, 0.30, false);
        debuff("piglin", "Piglin hung dữ", "Piglin gây thêm 40% sát thương", 9, PIGLIN_TAKEN, 0.40, false);
        debuff("flammable", "Dễ cháy", "+40% sát thương lửa", 12, FIRE_TAKEN, 0.40, false);
        debuff("slowdig", "Tay mỏi", "-15% tốc độ đào", 11, MINING, -0.15, false);
        debuff("insomnia", "Mất ngủ", "Không ngủ được, nhưng vẫn lưu được điểm hồi sinh", 12, NO_SLEEP, 1, true);
        debuff("lantern", "Đèn lồng sống", "Cơ thể luôn phát sáng", 7, GLOW, 1, true);
        debuff("slow", "Chậm chạp", "-8% tốc độ chạy", 14, SPEED, -0.08, false);
        debuff("target", "Bia tập bắn", "+30% sát thương tầm xa nhận vào", 15, RANGED_TAKEN, 0.30, false);
        debuff("frail", "Yếu ớt", "-1 tim tối đa", 14, MAX_HEALTH, -2, false);
        debuff("weakarm", "Tay mềm", "-10% sát thương cận chiến", 15, ATTACK, -0.10, false);
        debuff("rust", "Giáp gỉ", "-2 giáp", 14, ARMOR, -2, false);
        debuff("heal", "Vết thương khó lành", "-30% hồi máu", 19, HEALING, -0.30, false);
        debuff("glass", "Mong manh", "+12% mọi sát thương nhận vào", 24, DAMAGE_TAKEN, 0.12, false);
        debuff("sluggish", "Đánh chậm", "-15% tốc độ đánh", 18, ATTACK_SPEED, -0.15, false);
        debuff("hydro", "Sợ nước", "Mất máu khi ở trong nước", 26, WATER_HURTS, 1, true);
        debuff("sun", "Ma cà rồng", "Bị Yếu khi đứng dưới nắng", 22, SUN_WEAK, 1, true);
        debuff("cursed", "Lời nguyền", "-3 tim tối đa", 33, MAX_HEALTH, -6, false);
        debuff("paper", "Thân giấy", "+22% mọi sát thương nhận vào", 36, DAMAGE_TAKEN, 0.22, false);
        debuff("snail", "Rùa bò", "-18% tốc độ chạy", 31, SPEED, -0.18, false);
    }

    private static void add(List<Effect> list, Effect e) {
        list.add(e);
        if (BY_ID.put(e.id(), e) != null) throw new IllegalStateException("Trùng id " + e.id());
    }

    private static void buff(String id, String n, String d, Rarity r, int p, Stat s, double v) {
        add(BUFFS, new Effect(id, n, d, r, p, s, v, false));
    }

    private static void unique(String id, String n, String d, Rarity r, int p, Stat s) {
        add(BUFFS, new Effect(id, n, d, r, p, s, 1, true));
    }

    private static void debuff(String id, String n, String d, int p, Stat s, double v, boolean u) {
        add(DEBUFFS, new Effect(id, n, d, null, p, s, v, u));
    }

    public static Effect byId(String id) {
        return BY_ID.get(id);
    }

    private Catalog() {}
}
