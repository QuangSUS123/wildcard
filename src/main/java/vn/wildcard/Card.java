package vn.wildcard;

public record Card(Rarity rarity, Effect buff, Effect debuff, boolean hidden) {
    public String encode() {
        return rarity.name() + "," + buff.id() + "," + debuff.id() + "," + hidden;
    }

    /** Trả về null nếu dữ liệu cũ/hỏng. */
    public static Card decode(String s) {
        String[] p = s.split(",");
        if (p.length != 4) return null;
        Effect b = Catalog.byId(p[1]);
        Effect d = Catalog.byId(p[2]);
        if (b == null || d == null) return null;
        return new Card(Rarity.valueOf(p[0]), b, d, Boolean.parseBoolean(p[3]));
    }
}
