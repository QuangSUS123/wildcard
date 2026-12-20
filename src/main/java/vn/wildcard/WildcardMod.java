package vn.wildcard;

import com.google.gson.Gson;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.minecraft.ChatFormatting;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.event.entity.living.LivingFallEvent;
import net.minecraftforge.event.entity.player.PlayerEvent.BreakSpeed;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.event.entity.living.LivingDamageEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingEntityUseItemEvent;
import net.minecraftforge.event.entity.living.LivingHealEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.entity.player.PlayerSleepInBedEvent;
import net.minecraftforge.event.entity.player.PlayerXpEvent;
import net.minecraftforge.event.server.ServerStartedEvent;
import net.minecraftforge.event.server.ServerStoppingEvent;
import net.minecraftforge.common.ForgeMod;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitlesAnimationPacket;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.ZombifiedPiglin;
import net.minecraft.world.entity.monster.piglin.AbstractPiglin;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.LightLayer;

import java.util.*;

@Mod("wildcard")
public final class WildcardMod {
    static final int MYSTERY = 3;

    /** Trạng thái riêng từng người. */
    static final class Data {
        long heroReadyAt, frozenUntil;
        float lastExhaust;
        boolean healPending;
        double x, y, z;
        // Kỹ năng của thẻ điên khùng
        boolean wasSneaking, noFall, gliding;
        int sneakTicks, charge, airTicks, giftIn = 10, giantIn = 10, giantLeft;
        float maxFall;
        double chargeY;
        long bombReadyAt, wolvesReadyAt, timeReadyAt;

        boolean frozen() { return frozenUntil > System.currentTimeMillis(); }
    }

    /** Trạng thái chung của cả nhóm: thẻ đã nhận, lượt đang bầu. */
    static final class Team {
        final List<Effect> owned = new ArrayList<>();
        final List<Card> offer = new ArrayList<>();
        final Map<UUID, Integer> votes = new HashMap<>();
        final Set<UUID> viewing = new HashSet<>();
        int untilNext, chooseLeft, chooseTotal, rerolls, resolveIn;
        Map<Stat, Double> totals = new EnumMap<>(Stat.class);
    }

    private static final Map<UUID, Data> PLAYERS = new HashMap<>();
    private static Team team = new Team();

    static double get(Stat s) { return team.totals.getOrDefault(s, 0.0); }
    static boolean has(Stat s) { return get(s) > 0; }
    private static final Random RANDOM = new Random();
    private static int ticks;

    private static final Set<Item> FISH = Set.of(Items.COD, Items.COOKED_COD, Items.SALMON,
            Items.COOKED_SALMON, Items.TROPICAL_FISH, Items.PUFFERFISH);

    // ---------- Khởi động ----------

    public WildcardMod() {
        Storage.loadConfig();
        FMLJavaModLoadingContext.get().getModEventBus().addListener(WildcardMod::commonSetup);
        Abilities.register();
        MobStage.register();
        Events.register();

        var bus = MinecraftForge.EVENT_BUS;
        bus.addListener(WildcardMod::onStarted);
        bus.addListener(WildcardMod::onStopping);
        bus.addListener(WildcardMod::onLogin);
        bus.addListener(WildcardMod::onLogout);
        bus.addListener(WildcardMod::onRespawn);
        bus.addListener(WildcardMod::onServerTick);
        bus.addListener(WildcardMod::onAttack);
        bus.addListener(WildcardMod::onHurt);
        bus.addListener(WildcardMod::onDamaged);
        bus.addListener(WildcardMod::onDeath);
        bus.addListener(WildcardMod::onHeal);
        bus.addListener(WildcardMod::onXp);
        bus.addListener(WildcardMod::onSleep);
        bus.addListener(WildcardMod::onUseStart);
        bus.addListener(WildcardMod::onCommands);
        bus.addListener(WildcardMod::onFall);
        bus.addListener(WildcardMod::onJump);
        bus.addListener(WildcardMod::onBreakSpeed);
    }

    private static void commonSetup(FMLCommonSetupEvent event) {
        Net.init();
    }

    // ---------- Sự kiện Forge ----------

    private static void onStarted(ServerStartedEvent event) {
        PLAYERS.clear();
        load(event.getServer());
    }

    private static void onStopping(ServerStoppingEvent event) {
        MinecraftServer server = event.getServer();
        Events.shutdown(server);
        Abilities.shutdown();
        save(server);
        MobStage.set(0);
    }

    private static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer p)) return;
        apply(p);
        Events.syncFlags(p);
        if (!team.offer.isEmpty()) send(p, true);
    }

    private static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer p) || p.getServer() == null) return;
        MinecraftServer server = p.getServer();
        save(server);
        team.votes.remove(p.getUUID());
        team.viewing.remove(p.getUUID());
        for (ServerPlayer other : server.getPlayerList().getPlayers())
            if (other != p) send(other, false);
    }

    private static void onRespawn(PlayerEvent.PlayerRespawnEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        boolean died = !event.isEndConquered();
        if (died) {
            Data d = data(player);
            d.healPending = false;
            d.frozenUntil = 0;
            if (Storage.flag("reset-on-death", false)) {
                team.owned.clear();
                applyAll(player.getServer());
            }
        }
        apply(player);
        if (died) player.setHealth(player.getMaxHealth());
    }

    private static void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase == TickEvent.Phase.END) tick(event.getServer());
    }

    /** Chân mèo: giảm quãng đường rơi tính sát thương. */
    private static void onFall(LivingFallEvent event) {
        if (event.getEntity() instanceof ServerPlayer && get(Stat.SAFE_FALL) != 0)
            event.setDistance(Math.max(0f, event.getDistance() - (float) get(Stat.SAFE_FALL)));
    }

    /** Lò xo: cộng thêm vào lực nhảy (client dùng số do máy chủ gửi xuống). */
    private static void onJump(LivingEvent.LivingJumpEvent event) {
        if (!(event.getEntity() instanceof Player p)) return;
        double boost = p.level().isClientSide ? Events.jump : get(Stat.JUMP);
        if (boost == 0) return;
        var v = p.getDeltaMovement();
        p.setDeltaMovement(v.x, v.y + boost, v.z);
    }

    /** Thợ mỏ / Tay mỏi: nhân tốc độ đào (cả client lẫn máy chủ). */
    private static void onBreakSpeed(BreakSpeed event) {
        double m = event.getEntity().level().isClientSide ? Events.mining : get(Stat.MINING);
        if (m != 0) event.setNewSpeed(event.getNewSpeed() * (float) Math.max(0.05, 1 + m));
    }

    /** Chặn sát thương: đang đứng yên, rơi an toàn, đang mở bảng chọn. */
    private static void onAttack(LivingAttackEvent event) {
        LivingEntity entity = event.getEntity();
        DamageSource source = event.getSource();
        if (entity.level().isClientSide) return;
        if (source.is(DamageTypes.GENERIC_KILL) || source.is(DamageTypes.FELL_OUT_OF_WORLD)) return;
        if (source.getEntity() instanceof ServerPlayer a && data(a).frozen()) {
            event.setCanceled(true);
            return;
        }
        if (!(entity instanceof ServerPlayer p)) return;
        boolean block = data(p).frozen()
                || (source.is(DamageTypeTags.IS_FALL) && (data(p).noFall || (has(Stat.METEOR) && event.getAmount() >= 5)))
                || (Storage.flag("protect-while-choosing", true) && !team.offer.isEmpty()
                    && team.viewing.contains(p.getUUID()));
        if (block) event.setCanceled(true);
    }

    private static void onHurt(LivingHurtEvent event) {
        if (event.getEntity().level().isClientSide) return;
        event.setAmount(scaleDamage(event.getEntity(), event.getSource(), event.getAmount()));
    }

    private static void onDamaged(LivingDamageEvent event) {
        if (event.getEntity().level().isClientSide) return;
        afterDamage(event.getEntity(), event.getSource(), event.getAmount());
    }

    /** Hào quang nhân vật chính: sắp chết thì bất tử 3 giây (totem được ưu tiên vì Minecraft xử lý trước). */
    private static void onDeath(LivingDeathEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer p)) return;
        DamageSource source = event.getSource();
        if (source.is(DamageTypes.GENERIC_KILL) || source.is(DamageTypes.FELL_OUT_OF_WORLD)) return;
        Data d = data(p);
        long now = System.currentTimeMillis();
        if (!has(Stat.SECOND_LIFE) || now < d.heroReadyAt) return;
        d.heroReadyAt = now + 300_000;
        d.frozenUntil = now + 3_000;
        d.healPending = true;
        d.x = p.getX(); d.y = p.getY(); d.z = p.getZ();
        p.setHealth(1);
        event.setCanceled(true);
        sound(p, SoundEvents.TOTEM_USE, 1f);
        p.sendSystemMessage(text("Hào quang nhân vật chính kích hoạt!", ChatFormatting.GOLD));
    }

    private static void onHeal(LivingHealEvent event) {
        event.setAmount(scale(event.getEntity(), Stat.HEALING, event.getAmount()));
    }

    private static void onXp(PlayerXpEvent.XpChange event) {
        if (event.getAmount() <= 0) return;
        event.setAmount(Math.round(scale(event.getEntity(), Stat.XP, event.getAmount())));
    }

    private static void onSleep(PlayerSleepInBedEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer p) || !has(Stat.NO_SLEEP)) return;
        // Vẫn lưu điểm hồi sinh như khi bấm vào giường bình thường (sự kiện này chạy trước bước lưu của game)
        event.getOptionalPos().ifPresent(pos -> p.setRespawnPosition(p.level().dimension(), pos, p.getYRot(), false, true));
        p.displayClientMessage(text("Bạn bị mất ngủ, không ngủ được!", ChatFormatting.RED), true);
        event.setResult(Player.BedSleepingProblem.OTHER_PROBLEM);
    }

    private static void onUseStart(LivingEntityUseItemEvent.Start event) {
        if (event.getEntity() instanceof ServerPlayer p && FISH.contains(event.getItem().getItem())
                && has(Stat.NO_FISH)) {
            event.setCanceled(true);
            p.displayClientMessage(text("Bạn bị dị ứng hải sản!", ChatFormatting.RED), true);
            p.inventoryMenu.sendAllDataToRemote();
        }
    }

    private static void onCommands(RegisterCommandsEvent event) {
        for (String name : List.of("wc", "wildcard")) {
            event.getDispatcher().register(Commands.literal(name)
                    .executes(c -> command(c, ""))
                    .then(Commands.literal("list").executes(c -> command(c, "list")))
                    .then(Commands.literal("now").requires(s -> s.hasPermission(2))
                            .executes(c -> command(c, "now")))
                    .then(Commands.literal("event").requires(s -> s.hasPermission(2))
                            .then(Commands.argument("number", IntegerArgumentType.integer(0, 30))
                                    .executes(c -> {
                                        Events.force(c.getSource().getServer(),
                                                IntegerArgumentType.getInteger(c, "number"));
                                        return 1;
                                    })))
                    .then(Commands.literal("give").requires(s -> s.hasPermission(2))
                            .then(Commands.argument("id", StringArgumentType.word())
                                    .suggests((c, b) -> SharedSuggestionProvider.suggest(
                                            Catalog.BUFFS.stream().map(Effect::id), b))
                                    .executes(c -> give(c.getSource(), StringArgumentType.getString(c, "id")))))
                    .then(Commands.literal("reset").requires(s -> s.hasPermission(2))
                            .executes(c -> command(c, "reset"))));
        }
    }

    // ---------- Thẻ tạm thời (sự kiện Quà thần linh) ----------

    static boolean useful(Effect e) { return Roller.useful(e, team.owned); }

    static void addTemp(MinecraftServer server, List<Effect> effects) {
        team.owned.addAll(effects);
        applyAll(server);
    }

    static void removeTemp(MinecraftServer server, List<Effect> effects) {
        for (Effect e : effects) team.owned.remove(e);
        applyAll(server);
    }

    // ---------- Dữ liệu ----------

    static Data data(ServerPlayer p) {
        return PLAYERS.computeIfAbsent(p.getUUID(), id -> new Data());
    }

    private static void load(MinecraftServer server) {
        team = new Team();
        Storage.Saved s = Storage.read(server);
        MobStage.set(s == null ? 0 : s.stage);
        if (s == null) {
            team.untilNext = interval();
            return;
        }
        for (String id : s.owned.split(";")) {
            Effect e = Catalog.byId(id);
            if (e != null) team.owned.add(e);
        }
        for (String raw : s.offer.split(";")) {
            Card c = Card.decode(raw);
            if (c != null) team.offer.add(c);
        }
        team.untilNext = s.next;
        team.chooseLeft = s.choose;
        team.chooseTotal = Math.max(s.choose, chooseSeconds());
        team.rerolls = s.rerolls;
        team.totals = Roller.totals(team.owned);
        s.hero.forEach((id, time) -> {
            Data d = new Data();
            d.heroReadyAt = time;
            PLAYERS.put(UUID.fromString(id), d);
        });
    }

    private static void save(MinecraftServer server) {
        Storage.Saved s = new Storage.Saved();
        s.owned = String.join(";", team.owned.stream().map(Effect::id).toList());
        s.offer = String.join(";", team.offer.stream().map(Card::encode).toList());
        s.next = team.untilNext;
        s.stage = MobStage.get();
        s.choose = team.chooseLeft;
        s.rerolls = team.rerolls;
        PLAYERS.forEach((id, d) -> s.hero.put(id.toString(), d.heroReadyAt));
        Storage.write(server, s);
    }

    private static int interval() { return (int) Storage.number("interval-seconds", 300); }
    private static int chooseSeconds() { return (int) Math.max(5, Storage.number("choose-seconds", 30)); }

    // ---------- Áp dụng chỉ số ----------

    private static void applyAll(MinecraftServer server) {
        team.totals = Roller.totals(team.owned);
        for (ServerPlayer p : server.getPlayerList().getPlayers()) apply(p);
    }

    static void apply(ServerPlayer p) {
        team.totals = Roller.totals(team.owned);
        var add = AttributeModifier.Operation.ADDITION;
        var mul = AttributeModifier.Operation.MULTIPLY_BASE;
        attr(p, Attributes.MAX_HEALTH, get(Stat.MAX_HEALTH), add, "health");
        attr(p, Attributes.MOVEMENT_SPEED, get(Stat.SPEED), mul, "speed");
        attr(p, Attributes.ATTACK_DAMAGE, get(Stat.ATTACK), mul, "attack");
        attr(p, Attributes.ATTACK_SPEED, get(Stat.ATTACK_SPEED), mul, "attack_speed");
        attr(p, Attributes.ARMOR, get(Stat.ARMOR), add, "armor");
        attr(p, Attributes.ARMOR_TOUGHNESS, get(Stat.TOUGHNESS), add, "toughness");
        attr(p, Attributes.KNOCKBACK_RESISTANCE, get(Stat.KNOCKBACK_RES), add, "knockback");
        attr(p, Attributes.LUCK, get(Stat.LUCK), add, "luck");
        attr(p, ForgeMod.BLOCK_REACH.get(), get(Stat.REACH), add, "block_reach");
        attr(p, ForgeMod.ENTITY_REACH.get(), get(Stat.REACH), add, "entity_reach");
        attr(p, ForgeMod.STEP_HEIGHT_ADDITION.get(), get(Stat.STEP), add, "step");
        if (p.getHealth() > p.getMaxHealth()) p.setHealth(p.getMaxHealth());
        potions(p);
        Events.syncFlags(p);
    }

    private static void attr(ServerPlayer p, Attribute a, double value, AttributeModifier.Operation op, String name) {
        AttributeInstance inst = p.getAttribute(a);
        if (inst == null) return;
        UUID id = Abilities.uid(name);
        inst.removeModifier(id);
        if (value != 0) inst.addPermanentModifier(new AttributeModifier(id, name, value, op));
    }

    private static void potions(ServerPlayer p) {
        keep(p, has(Stat.NIGHT_VISION), MobEffects.NIGHT_VISION);
        keep(p, has(Stat.WATER_BREATHING), MobEffects.WATER_BREATHING);
        keep(p, has(Stat.FIRE_IMMUNE), MobEffects.FIRE_RESISTANCE);
        keep(p, has(Stat.GLOW), MobEffects.GLOWING);
    }

    private static void keep(ServerPlayer p, boolean wanted, MobEffect type) {
        if (wanted && !p.hasEffect(type))
            p.addEffect(new MobEffectInstance(type, MobEffectInstance.INFINITE_DURATION, 0, true, false, true));
    }

    // ---------- Gọi từ mixin ----------

    public static float scale(LivingEntity e, Stat stat, float amount) {
        return e instanceof ServerPlayer p ? (float) (amount * (1 + get(stat))) : amount;
    }

    public static float scaleDamage(LivingEntity victim, DamageSource source, float amount) {
        if (victim.level().isClientSide) return amount;
        if (source.is(DamageTypes.GENERIC_KILL) || source.is(DamageTypes.FELL_OUT_OF_WORLD)) return amount;
        boolean projectile = source.getDirectEntity() instanceof Projectile;
        Entity attacker = source.getEntity();
        double result = amount;
        // Quái đã được cường hóa theo giai đoạn Nether / End
        if (attacker instanceof LivingEntity mob) result *= MobStage.damageFactor(mob);
        result *= Events.damageFactor(victim, attacker);
        if (projectile && attacker instanceof ServerPlayer shooter) result *= 1 + get(Stat.BOW);
        if (victim instanceof ServerPlayer p) {
            result *= 1 + get(Stat.DAMAGE_TAKEN);
            if (projectile) result *= 1 + get(Stat.RANGED_TAKEN);
            if (source.is(DamageTypeTags.IS_FIRE)) result *= 1 + get(Stat.FIRE_TAKEN);
            if (source.is(DamageTypeTags.IS_FALL)) result *= 1 + get(Stat.FALL_TAKEN);
            if (attacker instanceof AbstractPiglin || attacker instanceof ZombifiedPiglin)
                result *= 1 + get(Stat.PIGLIN_TAKEN);
        }
        return (float) result;
    }

    public static void afterDamage(LivingEntity victim, DamageSource source, float dealt) {
        if (victim.level().isClientSide || dealt <= 0 || source.is(DamageTypes.THORNS)) return;
        Abilities.afterDamage(victim, source);
        if (source.getEntity() instanceof ServerPlayer p && p != victim && p.isAlive()) {
            double steal = get(Stat.LIFESTEAL);
            // setHealth để "Vết thương khó lành" không làm giảm hút máu
            if (steal > 0) p.setHealth(Math.min(p.getMaxHealth(), (float) (p.getHealth() + dealt * steal)));
        }
        boolean melee = source.is(DamageTypes.MOB_ATTACK) || source.is(DamageTypes.PLAYER_ATTACK);
        if (melee && victim instanceof ServerPlayer p && source.getEntity() instanceof LivingEntity enemy) {
            double thorns = get(Stat.THORNS);
            if (thorns > 0) enemy.hurt(p.damageSources().thorns(p), (float) (dealt * thorns));
        }
    }

    // ---------- Vòng lặp ----------

    /** Ăn ít no lâu / Háu ăn: nhân thêm lượng đói tiêu hao (Forge không có sự kiện riêng cho việc này). */
    private static void hunger(ServerPlayer p, Data d) {
        var food = p.getFoodData();
        float now = food.getExhaustionLevel();
        double mult = get(Stat.HUNGER);
        if (mult != 0 && now > d.lastExhaust) {
            food.addExhaustion((float) ((now - d.lastExhaust) * mult));
            now = food.getExhaustionLevel();
        }
        d.lastExhaust = now;
    }

    private static void tick(MinecraftServer server) {
        List<ServerPlayer> online = server.getPlayerList().getPlayers();
        if (online.isEmpty()) return;
        boolean second = ++ticks % 20 == 0;
        Abilities.runTasks();
        Events.tick(server);
        if (second) MobStage.check(server);
        for (ServerPlayer p : online) {
            if (!p.isAlive()) continue;
            Data d = data(p);
            if (d.frozen()) {
                p.teleportTo(d.x, d.y, d.z);
            } else if (d.healPending) {
                d.healPending = false;
                p.clearFire();
                p.setHealth(p.getMaxHealth() * 0.5f);
            }
            hunger(p, d);
            Abilities.tick(p, d, second);
            if (!second) continue;
            potions(p);
            if (has(Stat.WATER_HURTS) && p.isInWater()) p.hurt(p.damageSources().generic(), 1f);
            if (has(Stat.SUN_WEAK) && p.level().getDayTime() % 24000 < 12300
                    && p.level().getBrightness(LightLayer.SKY, p.blockPosition()) >= 15)
                p.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 60, 0));
        }

        if (!team.offer.isEmpty()) {
            // Mọi người đã vote: chờ 2 giây cho cả nhóm kịp nhìn rồi chốt
            if (team.resolveIn > 0 && --team.resolveIn == 0) resolve(server);
            else if (second) {
                if (--team.chooseLeft <= 0) resolve(server);
                else for (ServerPlayer p : online) {
                    send(p, false);
                    p.displayClientMessage(text("Vote Wildcard: còn " + team.chooseLeft
                            + " giây (gõ /wc để mở lại)", ChatFormatting.GOLD), true);
                }
            }
        } else if (second && --team.untilNext <= 0) {
            newOffer(server);
        }
    }

    // ---------- Lượt bầu ----------

    private static Card rollCard(Set<Effect> used) {
        Map<Rarity, Integer> weights = new EnumMap<>(Rarity.class);
        for (Rarity r : Rarity.values())
            weights.put(r, (int) Math.max(0, Storage.number("weight." + r.name(), r.weight)));
        return Roller.roll(RANDOM, team.owned, used, weights, Storage.number("hidden-chance", 0.15));
    }

    /** Thẻ bí ẩn: lợi ích và bất lợi bất kỳ, mọi thẻ cơ hội ngang nhau. */
    private static Card mysteryCard() {
        List<Effect> buffs = Catalog.BUFFS.stream().filter(e -> Roller.useful(e, team.owned)).toList();
        if (buffs.isEmpty()) buffs = Catalog.BUFFS.stream().filter(e -> !e.unique()).toList();
        Effect buff = buffs.get(RANDOM.nextInt(buffs.size()));
        List<Effect> debuffs = Catalog.DEBUFFS.stream()
                .filter(e -> !Roller.conflicts(buff, e) && Roller.useful(e, team.owned)).toList();
        if (debuffs.isEmpty())
            debuffs = Catalog.DEBUFFS.stream().filter(e -> !Roller.conflicts(buff, e)).toList();
        return new Card(buff.rarity(), buff, debuffs.get(RANDOM.nextInt(debuffs.size())), true);
    }

    private static void newOffer(MinecraftServer server) {
        team.offer.clear();
        team.votes.clear();
        team.viewing.clear();
        Set<Effect> used = new HashSet<>();
        for (int i = 0; i < MYSTERY; i++) {
            Card c = rollCard(used);
            used.add(c.buff());
            team.offer.add(c);
        }
        team.offer.add(mysteryCard());
        team.untilNext = interval();
        team.chooseLeft = team.chooseTotal = chooseSeconds();
        team.rerolls = (int) Storage.number("rerolls", 3);
        team.resolveIn = 0;
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            sound(p, SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, 1.2f);
            send(p, true);
        }
    }

    static void action(ServerPlayer p, int type, int index) {
        if (type == Net.CLOSED) {
            team.viewing.remove(p.getUUID());
            return;
        }
        if (team.offer.isEmpty()) return;
        if (type == Net.OPENED) {
            team.viewing.add(p.getUUID());
            return;
        }
        if (index < 0 || index >= team.offer.size()) return;
        List<ServerPlayer> online = p.getServer().getPlayerList().getPlayers();
        if (type == Net.VOTE) {
            team.votes.put(p.getUUID(), index);
            sound(p, SoundEvents.PLAYER_LEVELUP, 1.8f);
        } else if (type == Net.REROLL && index < MYSTERY && team.rerolls > 0) {
            Set<Effect> used = new HashSet<>();
            for (int i = 0; i < MYSTERY; i++) used.add(team.offer.get(i).buff());
            team.offer.set(index, rollCard(used));
            team.rerolls--;
            team.votes.values().removeIf(v -> v == index);
            for (ServerPlayer other : online) sound(other, SoundEvents.BOOK_PAGE_TURN, 1f);
        } else return;
        boolean everyone = online.stream()
                .filter(Net::canSend)
                .allMatch(o -> team.votes.containsKey(o.getUUID()));
        team.resolveIn = everyone ? 40 : 0;
        for (ServerPlayer other : online) send(other, false);
    }

    /** Thẻ nhiều vote nhất thắng; hòa (hoặc không ai vote) thì bốc ngẫu nhiên. */
    private static void resolve(MinecraftServer server) {
        int[] count = new int[team.offer.size()];
        for (int v : team.votes.values()) if (v < count.length) count[v]++;
        int best = 0;
        for (int n : count) best = Math.max(best, n);
        List<Integer> top = new ArrayList<>();
        for (int i = 0; i < count.length; i++) if (count[i] == best) top.add(i);
        int winner = top.get(RANDOM.nextInt(top.size()));
        Card c = team.offer.get(winner);

        team.offer.clear();
        team.votes.clear();
        team.viewing.clear();
        team.resolveIn = 0;
        team.owned.add(c.buff());
        team.owned.add(c.debuff());
        applyAll(server);
        save(server);

        String head = winner == MYSTERY ? "??? LÀ " + c.rarity().label.toUpperCase(Locale.ROOT)
                : c.rarity().label.toUpperCase(Locale.ROOT);
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            send(p, false);
            p.connection.send(new ClientboundSetTitlesAnimationPacket(10, 70, 20));
            p.connection.send(new ClientboundSetSubtitleTextPacket(text("+ " + c.buff().name(), ChatFormatting.GREEN)
                    .append(text("   - " + c.debuff().name(), ChatFormatting.RED))));
            p.connection.send(new ClientboundSetTitleTextPacket(text(head, color(c.rarity()))));
            p.sendSystemMessage(text("[" + c.rarity().label + "] ", color(c.rarity()))
                    .append(text("+ " + c.buff().name() + ": " + c.buff().desc(), ChatFormatting.GREEN)));
            p.sendSystemMessage(text("   - " + c.debuff().name() + ": " + c.debuff().desc(), ChatFormatting.RED));
            sound(p, SoundEvents.TOTEM_USE, 1f);
            p.serverLevel().sendParticles(ParticleTypes.TOTEM_OF_UNDYING,
                    p.getX(), p.getY() + 1, p.getZ(), 80, 0.4, 0.8, 0.4, 0.4);
        }
    }

    /** Gửi trạng thái lượt bầu; phần bị giấu không bao giờ được gửi xuống máy người chơi. */
    private static void send(ServerPlayer p, boolean open) {
        if (!Net.canSend(p)) return;
        View view = new View();
        view.open = open;
        view.secondsLeft = team.chooseLeft;
        view.totalSeconds = team.chooseTotal;
        view.rerolls = team.rerolls;
        for (int i = 0; i < team.offer.size(); i++) {
            Card c = team.offer.get(i);
            View.CardView v = new View.CardView();
            v.mystery = i == MYSTERY;
            if (!v.mystery) {
                v.rarity = c.rarity().ordinal();
                v.rarityName = c.rarity().label;
                v.buffName = c.buff().name();
                v.buffDesc = c.buff().desc();
                v.buffStat = c.buff().stat().name();
                v.hidden = c.hidden();
                if (!c.hidden()) {
                    v.debuffName = c.debuff().name();
                    v.debuffDesc = c.debuff().desc();
                    v.debuffStat = c.debuff().stat().name();
                }
            }
            for (var vote : team.votes.entrySet())
                if (vote.getValue() == i) v.voters.add(vote.getKey().toString());
            view.cards.add(v);
        }
        Net.sendState(p, new Gson().toJson(view));
    }

    private static net.minecraft.network.chat.MutableComponent text(String s, ChatFormatting color) {
        return Component.literal(s).withStyle(color);
    }

    private static ChatFormatting color(Rarity r) {
        return switch (r) {
            case COMMON -> ChatFormatting.WHITE;
            case UNCOMMON -> ChatFormatting.GREEN;
            case RARE -> ChatFormatting.AQUA;
            case EPIC -> ChatFormatting.LIGHT_PURPLE;
            case LEGENDARY -> ChatFormatting.GOLD;
        };
    }

    private static void sound(ServerPlayer p, SoundEvent s, float pitch) {
        p.playNotifySound(s, SoundSource.PLAYERS, 0.8f, pitch);
    }

    // ---------- Lệnh ----------

    /** Lệnh thử thẻ: /wc give <id> (không kèm bất lợi). */
    private static int give(CommandSourceStack source, String id) {
        Effect e = Catalog.byId(id);
        if (e == null) {
            source.sendFailure(Component.literal("Không có thẻ: " + id));
            return 0;
        }
        team.owned.add(e);
        applyAll(source.getServer());
        save(source.getServer());
        source.sendSuccess(() -> Component.literal("Đã nhận: " + e.name() + " - " + e.desc()), false);
        return 1;
    }

    private static int command(CommandContext<CommandSourceStack> c, String sub) throws CommandSyntaxException {
        ServerPlayer p = c.getSource().getPlayerOrException();
        MinecraftServer server = p.getServer();
        switch (sub) {
            case "now" -> {
                if (team.offer.isEmpty()) newOffer(server); else send(p, true);
            }
            case "reset" -> {
                for (ServerPlayer o : server.getPlayerList().getPlayers()) {
                    if (has(Stat.NIGHT_VISION)) o.removeEffect(MobEffects.NIGHT_VISION);
                    if (has(Stat.WATER_BREATHING)) o.removeEffect(MobEffects.WATER_BREATHING);
                    if (has(Stat.FIRE_IMMUNE)) o.removeEffect(MobEffects.FIRE_RESISTANCE);
                    if (has(Stat.GLOW)) o.removeEffect(MobEffects.GLOWING);
                }
                team.owned.clear();
                team.offer.clear();
                team.votes.clear();
                team.untilNext = interval();
                applyAll(server);
                save(server);
                for (ServerPlayer o : server.getPlayerList().getPlayers()) send(o, false);
                c.getSource().sendSuccess(() -> Component.literal("Đã xóa hiệu ứng của cả nhóm"), false);
            }
            case "list" -> {
                if (team.owned.isEmpty()) p.sendSystemMessage(Component.literal("Chưa có hiệu ứng nào."));
                for (Effect e : team.owned)
                    p.sendSystemMessage(text((e.rarity() != null ? "+ " : "- ") + e.name() + ": " + e.desc(),
                            e.rarity() != null ? ChatFormatting.GREEN : ChatFormatting.RED));
            }
            default -> {
                if (!team.offer.isEmpty()) send(p, true);
                else p.sendSystemMessage(text("Wildcard tiếp theo sau " + team.untilNext / 60 + " phút "
                        + team.untilNext % 60 + " giây", ChatFormatting.GOLD));
            }
        }
        return 1;
    }
}
