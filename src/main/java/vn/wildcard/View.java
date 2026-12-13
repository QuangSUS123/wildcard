package vn.wildcard;

import java.util.ArrayList;
import java.util.List;

/** Dữ liệu bảng bầu thẻ gửi từ server xuống client (dạng JSON). */
public final class View {
    public boolean open;
    public int secondsLeft, totalSeconds, rerolls;
    public List<CardView> cards = new ArrayList<>();

    public static final class CardView {
        public boolean mystery, hidden;
        public int rarity;
        public String rarityName, buffName, buffDesc, buffStat, debuffName, debuffDesc, debuffStat;
        public List<String> voters = new ArrayList<>();
    }
}
