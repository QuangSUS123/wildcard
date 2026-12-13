package vn.wildcard;

/** min/max là giới hạn tổng khi cộng dồn nhiều thẻ. */
public enum Stat {
    MAX_HEALTH(-14, 20), SPEED(-0.35, 0.50), ATTACK(-0.40, 0.80), ATTACK_SPEED(-0.30, 0.50),
    ARMOR(-8, 12), TOUGHNESS(0, 8), KNOCKBACK_RES(-0.5, 0.8), LUCK(-3, 5), SCALE(-0.30, 0.30),
    MINING(-0.40, 1.0), JUMP(-0.15, 0.35), SAFE_FALL(-2, 10), STEP(0, 0.6), REACH(-1, 2),
    DAMAGE_TAKEN(-0.35, 0.60), RANGED_TAKEN(-0.60, 0.80), FIRE_TAKEN(-0.70, 1.0),
    FALL_TAKEN(-0.80, 1.0), BOW(-0.40, 0.80), PIGLIN_TAKEN(0, 1.2), LIFESTEAL(0, 0.20),
    THORNS(0, 0.40), HUNGER(-0.60, 1.0), XP(-0.60, 1.5), HEALING(-0.60, 1.0),
    // Hiệu ứng bật/tắt (chỉ nhận một lần)
    NIGHT_VISION(0, 1), WATER_BREATHING(0, 1), FIRE_IMMUNE(0, 1), SECOND_LIFE(0, 1),
    NO_FISH(0, 1), NO_SLEEP(0, 1), GLOW(0, 1), WATER_HURTS(0, 1), SUN_WEAK(0, 1),
    // Thẻ điên khùng (v3)
    BOMB_EGG(0, 1), SUPER_PUNCH(0, 1), SUPER_JUMP(0, 1), MAGNET(0, 1), VEIN(0, 1), GIFT(0, 1),
    THUNDER(0, 1), SWAP(0, 1), WOLVES(0, 1), GOLDEN(0, 1), GLIDE(0, 1),
    METEOR(0, 1), TIME_STOP(0, 1), GIANT_FORM(0, 1), GAMBLE(0, 1);

    public final double min;
    public final double max;

    Stat(double min, double max) {
        this.min = min;
        this.max = max;
    }

    public double clamp(double v) {
        return Math.max(min, Math.min(max, v));
    }
}
