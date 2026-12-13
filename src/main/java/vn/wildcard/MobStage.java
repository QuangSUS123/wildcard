package vn.wildcard;

import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraft.ChatFormatting;
import net.minecraft.advancements.Advancement;
import net.minecraft.network.chat.Component;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitlesAnimationPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.boss.wither.WitherBoss;
import net.minecraft.world.entity.monster.Enemy;

/** Quái mạnh lên khi có người đạt thành tựu vào Nether (x1,5) và End (x2, thay cho x1,5). */
final class MobStage {
    private static final UUID ID = UUID.nameUUIDFromBytes("wildcard:mob_stage".getBytes(StandardCharsets.UTF_8));
    private static int stage;

    static void register() {
        MinecraftForge.EVENT_BUS.addListener(MobStage::onJoin);
    }

    private static void onJoin(EntityJoinLevelEvent event) {
        if (event.getLevel().isClientSide) return;
        if (event.getEntity() instanceof Enemy && event.getEntity() instanceof LivingEntity mob) buff(mob);
    }

    static void set(int value) { stage = value; }
    static int get() { return stage; }

    private static void buff(LivingEntity mob) {
        AttributeInstance health = mob.getAttribute(Attributes.MAX_HEALTH);
        if (stage == 0 || health == null) return;
        double bonus = stage == 1 ? 0.5 : 1.0;
        AttributeModifier old = health.getModifier(ID);
        if (old != null && old.getAmount() == bonus) return;
        float ratio = mob.getHealth() / mob.getMaxHealth();
        health.removeModifier(ID);
        health.addPermanentModifier(new AttributeModifier(ID, "wildcard_mob_stage", bonus, AttributeModifier.Operation.MULTIPLY_BASE));
        mob.setHealth(mob.getMaxHealth() * ratio);
        // Wither mới triệu hồi chỉ hồi một lượng cố định: bơm đầy máu khi nạp xong
        if (mob instanceof WitherBoss wither && wither.getInvulnerableTicks() > 0)
            Abilities.later(wither.getInvulnerableTicks() + 5, () -> wither.setHealth(wither.getMaxHealth()));
    }

    static double damageFactor(LivingEntity mob) {
        if (!(mob instanceof Enemy)) return 1;
        AttributeInstance health = mob.getAttribute(Attributes.MAX_HEALTH);
        AttributeModifier m = health == null ? null : health.getModifier(ID);
        return m == null ? 1 : 1 + m.getAmount();
    }

    /** Gọi mỗi giây: xem có ai vừa đạt thành tựu mới không. */
    static void check(MinecraftServer server) {
        int reached = stage;
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            if (done(server, p, "story/enter_the_end")) reached = 2;
            else if (done(server, p, "story/enter_the_nether")) reached = Math.max(reached, 1);
        }
        if (reached == stage) return;
        stage = reached;
        // Cường hóa luôn quái đang có mặt (Ender Dragon thường được nạp trước khi thành tựu được xét)
        for (ServerLevel level : server.getAllLevels())
            for (var entity : level.getAllEntities())
                if (entity instanceof Enemy && entity instanceof LivingEntity mob) buff(mob);
        String message = stage == 1
                ? "Quái vật đang trở nên điên loạn, chúng được tăng x1,5 máu và sát thương gây ra"
                : "Quái vật đang trở nên mất kiểm soát, chúng được tăng x2 máu và sát thương gây ra";
        ChatFormatting color = stage == 1 ? ChatFormatting.RED : ChatFormatting.DARK_PURPLE;
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            p.connection.send(new ClientboundSetTitlesAnimationPacket(10, 100, 20));
            p.connection.send(new ClientboundSetSubtitleTextPacket(Component.literal(
                    "Máu và sát thương quái " + (stage == 1 ? "x1,5" : "x2")).withStyle(ChatFormatting.GOLD)));
            p.connection.send(new ClientboundSetTitleTextPacket(Component.literal(
                    stage == 1 ? "QUÁI VẬT ĐIÊN LOẠN" : "MẤT KIỂM SOÁT").withStyle(color)));
            p.sendSystemMessage(Component.literal(message).withStyle(color));
            p.playNotifySound(SoundEvents.ENDER_DRAGON_GROWL, SoundSource.HOSTILE, 1f, 1f);
        }
    }

    private static boolean done(MinecraftServer server, ServerPlayer p, String path) {
        Advancement a = server.getAdvancements().getAdvancement(new ResourceLocation(path));
        return a != null && p.getAdvancements().getOrStartProgress(a).isDone();
    }
}
