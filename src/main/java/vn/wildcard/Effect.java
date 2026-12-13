package vn.wildcard;

/** power = độ mạnh (dùng để cân bằng). rarity chỉ có ở lợi ích. */
public record Effect(String id, String name, String desc, Rarity rarity, int power,
                     Stat stat, double value, boolean unique) {}
