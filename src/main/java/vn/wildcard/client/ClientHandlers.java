package vn.wildcard.client;

import com.google.gson.Gson;
import net.minecraft.client.Minecraft;
import vn.wildcard.Events;
import vn.wildcard.View;

/** Xử lý gói tin từ máy chủ trên client (chỉ chạy phía client). */
public final class ClientHandlers {
    public static void state(String json) {
        Minecraft client = Minecraft.getInstance();
        View view = new Gson().fromJson(json, View.class);
        if (client.screen instanceof WildcardScreen screen) {
            if (view.cards.isEmpty()) client.setScreen(null);
            else screen.update(view);
        } else if (view.open && !view.cards.isEmpty() && client.player != null) {
            if (client.player.containerMenu != client.player.inventoryMenu) client.player.closeContainer();
            client.setScreen(new WildcardScreen(view));
        }
    }

    public static void flags(int bits, int mining, int jump) {
        Events.invert = (bits & 1) != 0;
        Events.mining = mining / 1000.0;
        Events.jump = jump / 1000.0;
    }

    private ClientHandlers() {}
}
