package vn.wildcard.client;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.PlayerFaceRenderer;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import vn.wildcard.Net;
import vn.wildcard.View;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public final class WildcardScreen extends Screen {
    private static final int W = 130, H = 230, GAP = 10, TOP = 40;
    private static final int[] COLORS = {0xFFC8C8D0, 0xFF55FF55, 0xFF55A0FF, 0xFFC060FF, 0xFFFFAA00};

    private View view;
    private float scale;
    private int left, cardWidth, cardHeight, step;
    private final List<Button> rerolls = new ArrayList<>();

    WildcardScreen(View view) {
        super(Component.literal("Chọn một Wildcard"));
        this.view = view;
    }

    void update(View next) {
        view = next;
        refreshButtons();
    }

    @Override
    protected void init() {
        int n = view.cards.size();
        scale = Math.min(1.2f, Math.min((width - 20f) / (n * W + (n - 1) * GAP), (height - TOP - 55f) / H));
        cardWidth = Math.round(W * scale);
        cardHeight = Math.round(H * scale);
        step = Math.round((W + GAP) * scale);
        left = (width - (step * (n - 1) + cardWidth)) / 2;
        rerolls.clear();
        // Thẻ cuối là thẻ bí ẩn, không đổi được
        for (int i = 0; i < n - 1; i++) {
            int index = i;
            rerolls.add(addRenderableWidget(Button.builder(Component.literal("Reroll"),
                            b -> Net.sendToServer(new Net.Action(Net.REROLL, index)))
                    .bounds(left + i * step + 8, TOP + cardHeight + 28, cardWidth - 16, 20).build()));
        }
        refreshButtons();
        Net.sendToServer(new Net.Action(Net.OPENED, 0));
    }

    private void refreshButtons() {
        for (Button b : rerolls) {
            b.setMessage(Component.literal("Reroll (" + view.rerolls + ")"));
            b.active = view.rerolls > 0;
        }
    }

    private int cardAt(double x, double y) {
        for (int i = 0; i < view.cards.size(); i++) {
            int cx = left + i * step;
            if (x >= cx && x < cx + cardWidth && y >= TOP && y < TOP + cardHeight) return i;
        }
        return -1;
    }

    @Override
    public boolean mouseClicked(double x, double y, int button) {
        int i = cardAt(x, y);
        if (button == 0 && i >= 0) {
            Net.sendToServer(new Net.Action(Net.VOTE, i));
            return true;
        }
        return super.mouseClicked(x, y, button);
    }

    @Override
    public void renderBackground(GuiGraphics g) {
        g.fillGradient(0, 0, width, height, 0xB0000000, 0xD0100820);
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float delta) {
        renderBackground(g);
        super.render(g, mouseX, mouseY, delta);
        g.drawCenteredString(font, "§lChọn một Wildcard", width / 2, 8, 0xFFFFAA00);
        int barLeft = width / 2 - 90;
        int filled = 180 * Math.max(0, view.secondsLeft) / Math.max(1, view.totalSeconds);
        g.fill(barLeft, 23, barLeft + 180, 27, 0xFF505058);
        g.fill(barLeft, 23, barLeft + filled, 27, view.secondsLeft <= 5 ? 0xFFFF5555 : 0xFFFFD050);
        g.drawString(font, "Còn " + view.secondsLeft + " giây", barLeft + 186, 21, 0xFFFFD050);

        int hover = cardAt(mouseX, mouseY);
        String me = minecraft.player == null ? "" : minecraft.player.getStringUUID();
        for (int i = 0; i < view.cards.size(); i++) {
            View.CardView c = view.cards.get(i);
            int x = left + i * step;
            g.pose().pushPose();
            g.pose().translate(x, TOP - (i == hover ? 5 : 0), 0);
            g.pose().scale(scale, scale, 1);
            card(g, c, i == hover, c.voters.contains(me));
            g.pose().popPose();
            voters(g, c, x, TOP + cardHeight + 4);
        }
    }

    private void card(GuiGraphics g, View.CardView c, boolean hover, boolean mine) {
        // Thẻ bí ẩn đổi màu liên tục
        int color = c.mystery
                ? 0xFF000000 | Mth.hsvToRgb((System.currentTimeMillis() % 3000) / 3000f, 0.7f, 1f)
                : COLORS[Math.max(0, Math.min(c.rarity, COLORS.length - 1))];
        if (hover || mine) g.fill(-4, -4, W + 4, H + 4, mine ? 0xFFFFFFFF : 0xFFFFE060);
        g.fill(-2, -2, W + 2, H + 2, color);
        g.fill(1, 1, W - 1, H - 1, 0xFF17151D);
        g.fillGradient(1, 1, W - 1, 24, (color & 0x00FFFFFF) | 0x90000000, 0x00000000);
        g.drawCenteredString(font, "§l" + (c.mystery ? "???" : c.rarityName), W / 2, 8, color);

        if (c.mystery) {
            big(g, "???", 62, 4f, color);
            wrapped(g, "Thẻ bí ẩn: có thể là bất kỳ thẻ nào", 10, 118, W - 20, 0xFFAAAAAA);
            big(g, "?", 150, 3f, color);
            wrapped(g, "Chỉ được tiết lộ sau khi đã chọn", 10, 190, W - 20, 0xFFAAAAAA);
        } else {
            g.drawString(font, "§lLỢI ÍCH", 8, 28, 0xFF55FF55);
            g.renderItem(new ItemStack(icon(c.buffStat)), W - 24, 26);
            int y = wrapped(g, "§l" + c.buffName, 8, 40, W - 30, 0xFF80FF80);
            wrapped(g, c.buffDesc, 8, y + 3, W - 14, 0xFFFFFFFF);

            g.fill(8, 148, W - 8, 150, 0xFF55555F);
            g.drawString(font, "§lBẤT LỢI", 8, 155, 0xFFFF6060);
            if (c.hidden) {
                big(g, "???", 172, 3f, 0xFFFF6060);
                wrapped(g, "Tiết lộ sau khi chọn", 8, 208, W - 14, 0xFFAAAAAA);
            } else {
                g.renderItem(new ItemStack(icon(c.debuffStat)), W - 24, 153);
                int dy = wrapped(g, "§l" + c.debuffName, 8, 167, W - 30, 0xFFFF8080);
                wrapped(g, c.debuffDesc, 8, dy + 3, W - 14, 0xFFFFFFFF);
            }
        }
    }

    private void big(GuiGraphics g, String s, int y, float size, int color) {
        g.pose().pushPose();
        g.pose().translate(W / 2f, y, 0);
        g.pose().scale(size, size, 1);
        g.drawCenteredString(font, s, 0, 0, color);
        g.pose().popPose();
    }

    private int wrapped(GuiGraphics g, String s, int x, int y, int maxWidth, int color) {
        for (FormattedCharSequence line : font.split(Component.literal(s), maxWidth)) {
            g.drawString(font, line, x, y, color);
            y += 10;
        }
        return y;
    }

    /** Đầu và tên người đã vote, nằm ngay dưới thẻ. */
    private void voters(GuiGraphics g, View.CardView c, int x, int y) {
        int count = c.voters.size();
        if (count == 0 || minecraft.getConnection() == null) return;
        int slot = Math.min(36, cardWidth / count);
        int start = x + (cardWidth - slot * count) / 2;
        for (int i = 0; i < count; i++) {
            PlayerInfo info = minecraft.getConnection().getPlayerInfo(UUID.fromString(c.voters.get(i)));
            if (info == null) continue;
            int cx = start + i * slot + slot / 2;
            PlayerFaceRenderer.draw(g, info.getSkinLocation(), cx - 6, y, 12);
            String name = font.plainSubstrByWidth(info.getProfile().getName(), slot);
            g.drawCenteredString(font, name, cx, y + 14, 0xFFFFFFFF);
        }
    }

    private static Item icon(String stat) {
        return switch (stat) {
            case "MAX_HEALTH" -> Items.GOLDEN_APPLE;
            case "SPEED" -> Items.SUGAR;
            case "ATTACK", "ATTACK_SPEED" -> Items.IRON_SWORD;
            case "ARMOR", "DAMAGE_TAKEN" -> Items.IRON_CHESTPLATE;
            case "RANGED_TAKEN" -> Items.SHIELD;
            case "BOW" -> Items.BOW;
            case "MINING" -> Items.IRON_PICKAXE;
            case "SAFE_FALL", "FALL_TAKEN" -> Items.FEATHER;
            case "JUMP" -> Items.SLIME_BALL;
            case "FIRE_TAKEN", "FIRE_IMMUNE" -> Items.BLAZE_POWDER;
            case "XP" -> Items.EXPERIENCE_BOTTLE;
            case "HUNGER" -> Items.COOKED_BEEF;
            case "LUCK" -> Items.RABBIT_FOOT;
            case "NO_FISH" -> Items.COD;
            case "NO_SLEEP" -> Items.RED_BED;
            case "WATER_HURTS", "WATER_BREATHING" -> Items.WATER_BUCKET;
            case "NIGHT_VISION" -> Items.ENDER_EYE;
            case "SECOND_LIFE" -> Items.TOTEM_OF_UNDYING;
            case "PIGLIN_TAKEN" -> Items.GOLD_INGOT;
            case "LIFESTEAL" -> Items.REDSTONE;
            case "THORNS" -> Items.CACTUS;
            case "GLOW" -> Items.GLOWSTONE_DUST;
            case "BOMB_EGG" -> Items.EGG;
            case "SUPER_PUNCH" -> Items.PISTON;
            case "SUPER_JUMP" -> Items.FIREWORK_ROCKET;
            case "MAGNET" -> Items.LODESTONE;
            case "VEIN" -> Items.DIAMOND_PICKAXE;
            case "GIFT" -> Items.CHEST;
            case "THUNDER" -> Items.LIGHTNING_ROD;
            case "SWAP" -> Items.ENDER_PEARL;
            case "WOLVES" -> Items.BONE;
            case "GOLDEN" -> Items.GOLD_BLOCK;
            case "GLIDE" -> Items.ELYTRA;
            case "METEOR" -> Items.MAGMA_BLOCK;
            case "TIME_STOP" -> Items.CLOCK;
            case "GIANT_FORM" -> Items.ZOMBIE_HEAD;
            case "GAMBLE" -> Items.WITHER_SKELETON_SKULL;
            default -> Items.NETHER_STAR;
        };
    }

    @Override
    public void removed() {
        if (minecraft.getConnection() != null) Net.sendToServer(new Net.Action(Net.CLOSED, 0));
    }

    @Override
    public boolean isPauseScreen() { return false; }
}
