package vn.wildcard;

/** ratio = "giá" của bất lợi so với lợi ích: càng hiếm càng lời. */
public enum Rarity {
    COMMON("Phổ thông", 50, 0.80),
    UNCOMMON("Không phổ biến", 28, 0.72),
    RARE("Hiếm", 14, 0.65),
    EPIC("Sử thi", 6, 0.60),
    LEGENDARY("Huyền thoại", 2, 0.55);

    public final String label;
    public final int weight;
    public final double ratio;

    Rarity(String label, int weight, double ratio) {
        this.label = label;
        this.weight = weight;
        this.ratio = ratio;
    }
}
