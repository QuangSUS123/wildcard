package vn.wildcard;

import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitlesAnimationPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;

import java.util.*;

/** 30 sự kiện điên rồ: cứ 5 phút bốc ngẫu nhiên một sự kiện. */
public final class Events {
    // Cờ dùng chung cho cả server và client (mixin đọc)
    public static volatile boolean invert;
    // Chỉ số client tự áp dụng (máy chủ gửi xuống): tốc độ đào, độ cao nhảy
    public static volatile double mining, jump;

    private static final String[] NAMES = {
            "ĐẢO NGƯỢC ĐIỀU KHIỂN", "MƯA THIÊN THẠCH LỬA", "MƯA SÉT", "TRỌNG LỰC MẶT TRĂNG", "BÃO NHẢY",
            "TỐC ĐỘ ÁNH SÁNG", "QUÁI TĂNG TỐC", "HOÁN ĐỔI HỖN LOẠN", "BÃO TUYẾT", "ĐÊM ĐỔ BỘ",
            "KẺ BỊ TRUY NÃ", "CHUNG MỘT TRÁI TIM", "TIỆC THUỐC HỖN LOẠN", "ĐỔI ĐỒ LUNG TUNG", "ẢO GIÁC",
            "BOSS CHỚP NHOÁNG", "TIỆC BUFFET TRÊN TRỜI", "GIÓ LỐC", "MƯA KINH NGHIỆM", "KÍNH VỠ",
            "ĐÈN ĐỎ, ĐÈN XANH", "BOM KHOAI TÂY NÓNG", "HOÁN ĐỔI HÀNH TRANG", "CHẠY ĐUA KHO BÁU",
            "LÀN SÓNG XÁC SỐNG", "THI DIỆT QUÁI", "TRÁO MÁU", "GIÁP GIẤY", "HƯU CHIẾN", "QUÀ THẦN LINH"};
    private static final String[] DESCS = {
            "Đi trái thành phải, tiến thành lùi!", "Cầu lửa rơi từ trời, chạy đi!", "Sét đánh ngẫu nhiên quanh bạn!",
            "Nhảy cực cao, rơi chậm như lông vũ", "Cả nhóm bị tung lên trời!", "Cả nhóm chạy nhanh gấp đôi!",
            "Quái xung quanh chạy nhanh khủng khiếp!", "Cứ 10 giây, mọi người đổi chỗ cho nhau", "Trời lạnh cóng, hãy lại gần lửa!",
            "Trời tối sập, zombie tí hon siêu tốc ập tới", "Một người bị cả bầy quái truy đuổi!",
            "Máu của mọi người được chia đều", "Mỗi vài giây một hiệu ứng thuốc ngẫu nhiên", "Thanh vật phẩm bị xáo trộn!",
            "Bạn nghe thấy gì đó phía sau...", "Hạ nó để nhận chiến lợi phẩm khổng lồ!", "Đồ ăn rơi từ trời!",
            "Gió thổi mạnh, đẩy cả nhóm đi!", "Cục kinh nghiệm rơi như mưa!", "Mọi sát thương của người chơi gấp đôi!",
            "Đèn đỏ phải đứng yên, ai cử động bị mất máu", "Chuyền bom bằng cách đánh người khác, hết giờ là nổ",
            "Cứ 15 giây cả nhóm đổi trọn bộ đồ cho nhau", "Rương kho báu xuất hiện ở xa, ai tới trước nhận hết",
            "Zombie và skeleton giáp kim cương ập tới!", "Ai hạ nhiều quái nhất thắng phần thưởng",
            "Máu của mọi người bị tráo cho nhau", "Giáp mất tác dụng, gần như không còn phòng thủ",
            "Quái vật ngừng tấn công, tranh thủ xây dựng", "Cả nhóm nhận 3 thẻ tạm thời, không có bất lợi"};
    private static final int[] SECONDS = {30, 30, 30, 60, 5, 45, 60, 60, 45, 90, 60, 60, 60, 45, 60, 240, 30, 30, 20, 60,
            60, 90, 45, 120, 60, 90, 5, 60, 45, 60};
    private static final Random RANDOM = new Random();

    private static int active = -1, left, nextIn = -1, last = -1;
    private static long ticks;
    private static final Set<LivingEntity> affected = new HashSet<>();
    private static final List<Zombie> invaders = new ArrayList<>();
    private static UUID wanted;
    private static double windX, windZ;
    private static Zombie boss;

    public static boolean glass() { return active == 19; }

    static int active() { return active; }

    /** Rút ngắn sự kiện đang chạy: sẽ kết thúc ở giây kế tiếp. */
    static void shorten() { left = 1; }

    static double damageFactor(LivingEntity victim, net.minecraft.world.entity.Entity attacker) {
        return glass() && (victim instanceof ServerPlayer || attacker instanceof ServerPlayer) ? 2 : 1;
    }

    static void register() {
        MinecraftForge.EVENT_BUS.addListener(Events::onDeath);
        MoreEvents.register();
    }

    private static void onDeath(LivingDeathEvent event) {
        LivingEntity entity = event.getEntity();
        if (entity != boss || !(entity.level() instanceof ServerLevel level)) return;
        boss = null;
        double x = entity.getX(), y = entity.getY() + 0.5, z = entity.getZ();
        for (ItemStack loot : List.of(new ItemStack(Items.DIAMOND, 8), new ItemStack(Items.NETHERITE_SCRAP, 4),
                new ItemStack(Items.GOLDEN_APPLE, 4), new ItemStack(Items.TOTEM_OF_UNDYING),
                new ItemStack(Items.ENCHANTED_GOLDEN_APPLE), new ItemStack(Items.EXPERIENCE_BOTTLE, 32)))
            level.addFreshEntity(new ItemEntity(level, x, y, z, loot));
        for (ServerPlayer p : level.getServer().getPlayerList().getPlayers())
            p.sendSystemMessage(Component.literal("Boss chớp nhoáng đã bị hạ gục!").withStyle(ChatFormatting.GOLD));
    }

    // ---------- Vòng lặp ----------

    static void tick(MinecraftServer server) {
        if (!Storage.flag("events", true)) return;
        List<ServerPlayer> ps = server.getPlayerList().getPlayers().stream().filter(ServerPlayer::isAlive).toList();
        if (ps.isEmpty()) return;
        ticks++;
        if (active >= 0) perTick(ps);
        if (ticks % 20 != 0) return;
        if (nextIn < 0) nextIn = (int) Storage.number("event-first-seconds", 150);
        if (active >= 0) {
            perSecond(server, ps);
            if (--left <= 0) end(server);
        }
        if (--nextIn <= 0) {
            nextIn = (int) Storage.number("event-seconds", 300);
            int id = -1;
            for (int attempt = 0; attempt < 100; attempt++) {
                int candidate = RANDOM.nextInt(NAMES.length);
                if (candidate != last && !MoreEvents.disabled(candidate)) {
                    id = candidate;
                    break;
                }
            }
            if (id >= 0) start(server, id);
        }
    }

    /** /wc event <1-20>; 0 để dừng sự kiện đang chạy. */
    static void force(MinecraftServer server, int number) {
        if (number == 0) {
            end(server);
            return;
        }
        if (number >= 1 && number <= NAMES.length) start(server, number - 1);
    }

    static void shutdown(MinecraftServer server) {
        end(server);
        nextIn = -1;
        last = -1;
    }

    static void syncFlags(MinecraftServer server) {
        for (ServerPlayer p : server.getPlayerList().getPlayers()) syncFlags(p);
    }

    static void syncFlags(ServerPlayer p) {
        if (Net.canSend(p)) Net.sendFlags(p, invert ? 1 : 0,
                (int) Math.round(WildcardMod.get(Stat.MINING) * 1000), (int) Math.round(WildcardMod.get(Stat.JUMP) * 1000));
    }

    // ---------- Bắt đầu / kết thúc ----------

    private static void start(MinecraftServer server, int id) {
        if (active >= 0) end(server);
        active = id;
        last = id;
        left = SECONDS[id];
        List<ServerPlayer> ps = server.getPlayerList().getPlayers();
        for (ServerPlayer p : ps) {
            p.connection.send(new ClientboundSetTitlesAnimationPacket(10, 60, 20));
            p.connection.send(new ClientboundSetSubtitleTextPacket(
                    Component.literal(DESCS[id]).withStyle(ChatFormatting.YELLOW)));
            p.connection.send(new ClientboundSetTitleTextPacket(
                    Component.literal(NAMES[id]).withStyle(ChatFormatting.LIGHT_PURPLE)));
            p.sendSystemMessage(Component.literal("[Sự kiện] " + NAMES[id] + ": " + DESCS[id]
                    + (SECONDS[id] > 5 ? " (" + SECONDS[id] + " giây)" : "")).withStyle(ChatFormatting.LIGHT_PURPLE));
            p.playNotifySound(SoundEvents.ENDER_DRAGON_GROWL, SoundSource.PLAYERS, 0.6f, 1.4f);
        }
        List<ServerPlayer> alive = ps.stream().filter(ServerPlayer::isAlive).toList();
        if (id >= 20) {
            MoreEvents.start(server, id, alive);
            return;
        }
        switch (id) {
            case 0 -> { invert = true; syncFlags(server); }
            case 4 -> {
                for (ServerPlayer p : alive) {
                    var v = p.getDeltaMovement();
                    p.setDeltaMovement(v.x, 2.0, v.z);
                    p.hurtMarked = true;
                    WildcardMod.Data d = WildcardMod.data(p);
                    d.noFall = true;
                    d.airTicks = 0;
                }
            }
            case 5 -> {
                for (ServerPlayer p : alive)
                    Abilities.modifier(p, Attributes.MOVEMENT_SPEED, "ev_speed", true, 1.0,
                            AttributeModifier.Operation.MULTIPLY_BASE);
            }
            case 9 -> {
                ServerLevel overworld = server.overworld();
                long t = overworld.getDayTime();
                if (t % 24000 < 13000) overworld.setDayTime(t - t % 24000 + 18000);
            }
            case 10 -> {
                ServerPlayer target = alive.get(RANDOM.nextInt(alive.size()));
                wanted = target.getUUID();
                for (ServerPlayer p : ps)
                    p.sendSystemMessage(Component.literal(target.getName().getString()
                            + " bị truy nã! Cả bầy quái đang lao tới.").withStyle(ChatFormatting.RED));
            }
            case 15 -> spawnBoss(alive.get(RANDOM.nextInt(alive.size())), server);
            case 17 -> newWind();
            default -> { }
        }
    }

    private static void end(MinecraftServer server) {
        if (active < 0) return;
        int id = active;
        active = -1;
        if (id >= 20) MoreEvents.end(server, id);
        switch (id) {
            case 0 -> { invert = false; syncFlags(server); }
            case 5 -> {
                for (ServerPlayer p : server.getPlayerList().getPlayers())
                    Abilities.modifier(p, Attributes.MOVEMENT_SPEED, "ev_speed", false, 0,
                            AttributeModifier.Operation.MULTIPLY_BASE);
            }
            case 6 -> {
                for (LivingEntity m : affected)
                    Abilities.modifier(m, Attributes.MOVEMENT_SPEED, "ev_mob_speed", false, 0,
                            AttributeModifier.Operation.MULTIPLY_BASE);
                affected.clear();
            }
            case 8 -> {
                for (ServerPlayer p : server.getPlayerList().getPlayers()) p.setTicksFrozen(0);
            }
            case 9 -> {
                invaders.forEach(Zombie::discard);
                invaders.clear();
            }
            case 10 -> {
                ServerPlayer p = wanted == null ? null : server.getPlayerList().getPlayer(wanted);
                if (p != null) p.removeEffect(MobEffects.GLOWING);
                wanted = null;
            }
            case 15 -> {
                if (boss != null && boss.isAlive()) boss.discard();
                boss = null;
            }
            default -> { }
        }
        for (ServerPlayer p : server.getPlayerList().getPlayers())
            p.sendSystemMessage(Component.literal("[Sự kiện] " + NAMES[id] + " đã kết thúc.")
                    .withStyle(ChatFormatting.GRAY));
    }

    // ---------- Mỗi tick ----------

    private static void perTick(List<ServerPlayer> ps) {
        if (active >= 20) {
            MoreEvents.tick(active, ps);
            return;
        }
        switch (active) {
            case 1 -> {
                if (ticks % 10 == 0) for (ServerPlayer p : ps) meteor(p);
            }
            case 2 -> {
                if (ticks % 15 == 0) for (ServerPlayer p : ps) strike(p);
            }
            case 11 -> {
                if (ticks % 5 == 0 && ps.size() > 1) {
                    float sum = 0;
                    for (ServerPlayer p : ps) sum += p.getHealth();
                    float avg = sum / ps.size();
                    for (ServerPlayer p : ps)
                        if (Math.abs(p.getHealth() - avg) > 0.01f) p.setHealth(Math.min(avg, p.getMaxHealth()));
                }
            }
            case 16 -> {
                if (ticks % 10 == 0) for (ServerPlayer p : ps) rain(p, foodDrop());
            }
            case 17 -> {
                if (ticks % 2 == 0) for (ServerPlayer p : ps) {
                    p.setDeltaMovement(p.getDeltaMovement().add(windX * 0.09, 0, windZ * 0.09));
                    p.hurtMarked = true;
                }
            }
            case 18 -> {
                if (ticks % 4 == 0) for (ServerPlayer p : ps) {
                    ServerLevel level = p.serverLevel();
                    level.addFreshEntity(new ExperienceOrb(level, p.getX() + spread(6), p.getY() + 6,
                            p.getZ() + spread(6), 4));
                }
            }
            default -> { }
        }
    }

    // ---------- Mỗi giây ----------

    private static void perSecond(MinecraftServer server, List<ServerPlayer> ps) {
        int elapsed = SECONDS[active] - left;
        if (active >= 20) {
            MoreEvents.second(server, active, ps, elapsed);
            return;
        }
        switch (active) {
            case 3 -> {
                for (ServerPlayer p : ps) {
                    p.addEffect(new MobEffectInstance(MobEffects.JUMP, 60, 3, true, false, false));
                    p.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, 60, 0, true, false, false));
                }
            }
            case 5 -> {
                for (ServerPlayer p : ps)
                    Abilities.modifier(p, Attributes.MOVEMENT_SPEED, "ev_speed", true, 1.0,
                            AttributeModifier.Operation.MULTIPLY_BASE);
            }
            case 6 -> {
                for (ServerPlayer p : ps)
                    for (Mob m : p.serverLevel().getEntitiesOfClass(Mob.class, p.getBoundingBox().inflate(24),
                            e -> e instanceof Enemy && !affected.contains(e))) {
                        Abilities.modifier(m, Attributes.MOVEMENT_SPEED, "ev_mob_speed", true, 0.8,
                                AttributeModifier.Operation.MULTIPLY_BASE);
                        affected.add(m);
                    }
            }
            case 17 -> {
                if (elapsed > 0 && elapsed % 10 == 0) newWind();
            }
            case 7 -> {
                if (elapsed > 0 && elapsed % 10 == 0) swap(ps);
            }
            case 8 -> {
                for (ServerPlayer p : ps) {
                    p.serverLevel().sendParticles(ParticleTypes.SNOWFLAKE, p.getX(), p.getY() + 2, p.getZ(),
                            40, 6, 3, 6, 0.02);
                    if (!warm(p)) p.setTicksFrozen(p.getTicksRequiredToFreeze() + 40);
                }
            }
            case 9 -> invade(ps);
            case 10 -> {
                ServerPlayer target = wanted == null ? null : server.getPlayerList().getPlayer(wanted);
                if (target == null || !target.isAlive()) return;
                target.addEffect(new MobEffectInstance(MobEffects.GLOWING, 60, 0, true, false, false));
                for (Mob m : target.serverLevel().getEntitiesOfClass(Mob.class,
                        target.getBoundingBox().inflate(40), e -> e instanceof Enemy))
                    m.setTarget(target);
            }
            case 12 -> {
                if (elapsed % 4 == 0) for (ServerPlayer p : ps) p.addEffect(randomPotion());
            }
            case 13 -> {
                if (elapsed > 0 && elapsed % 15 == 0) for (ServerPlayer p : ps) shuffleHotbar(p);
            }
            case 14 -> {
                if (RANDOM.nextInt(3) == 0)
                    scare(ps.get(RANDOM.nextInt(ps.size())));
            }
            case 15 -> {
                if (boss != null && boss.isAlive()) boss.setTarget(ps.get(0));
            }
            default -> { }
        }
    }

    // ---------- Chi tiết từng sự kiện ----------

    private static void newWind() {
        double angle = RANDOM.nextDouble() * Math.PI * 2;
        windX = Math.cos(angle);
        windZ = Math.sin(angle);
    }

    private static double spread(double r) { return (RANDOM.nextDouble() * 2 - 1) * r; }

    /** Độ cao mặt đất quanh người chơi (trong hang hoặc Nether thì dùng độ cao người chơi). */
    private static int groundY(ServerPlayer p, int x, int z) {
        ServerLevel level = p.serverLevel();
        if (level.dimensionType().hasCeiling()) return p.blockPosition().getY();
        int surface = level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z);
        return Math.abs(surface - p.getBlockY()) > 6 ? p.blockPosition().getY() : surface;
    }

    private static void meteor(ServerPlayer p) {
        ServerLevel level = p.serverLevel();
        int x = (int) (p.getX() + spread(14)), z = (int) (p.getZ() + spread(14));
        int y = groundY(p, x, z);
        level.sendParticles(ParticleTypes.FLAME, x + 0.5, y + 8, z + 0.5, 25, 0.1, 4, 0.1, 0.02);
        level.sendParticles(ParticleTypes.LAVA, x + 0.5, y + 1, z + 0.5, 6, 0.8, 0.1, 0.8, 0);
        Abilities.later(25, () -> level.explode(null, x + 0.5, y + 0.5, z + 0.5, 2.5f,
                Level.ExplosionInteraction.NONE));
    }

    private static void strike(ServerPlayer p) {
        ServerLevel level = p.serverLevel();
        int x = (int) (p.getX() + spread(10)), z = (int) (p.getZ() + spread(10));
        int y = groundY(p, x, z);
        LightningBolt bolt = EntityType.LIGHTNING_BOLT.create(level);
        if (bolt == null) return;
        bolt.moveTo(x + 0.5, y, z + 0.5);
        bolt.setVisualOnly(true);
        level.addFreshEntity(bolt);
        for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class,
                new net.minecraft.world.phys.AABB(x - 2.5, y - 2, z - 2.5, x + 3.5, y + 4, z + 3.5)))
            e.hurt(level.damageSources().lightningBolt(), 5f);
    }

    private static void swap(List<ServerPlayer> ps) {
        Map<ServerLevel, List<ServerPlayer>> byLevel = new HashMap<>();
        for (ServerPlayer p : ps) byLevel.computeIfAbsent(p.serverLevel(), k -> new ArrayList<>()).add(p);
        for (List<ServerPlayer> group : byLevel.values()) {
            if (group.size() >= 2) {
                List<ServerPlayer> shuffled = new ArrayList<>(group);
                Collections.shuffle(shuffled, RANDOM);
                var first = shuffled.get(0).position();
                for (int i = 0; i < shuffled.size(); i++) {
                    var to = i + 1 < shuffled.size() ? shuffled.get(i + 1).position() : first;
                    shuffled.get(i).teleportTo(to.x, to.y, to.z);
                }
            } else {
                // Chơi một mình: đổi chỗ với quái gần nhất
                ServerPlayer p = group.get(0);
                List<Mob> mobs = p.serverLevel().getEntitiesOfClass(Mob.class, p.getBoundingBox().inflate(30),
                        e -> e instanceof Enemy);
                if (mobs.isEmpty()) continue;
                Mob m = mobs.get(RANDOM.nextInt(mobs.size()));
                var a = p.position();
                var b = m.position();
                p.teleportTo(b.x, b.y, b.z);
                m.moveTo(a.x, a.y, a.z);
            }
        }
    }

    private static boolean warm(ServerPlayer p) {
        BlockPos c = p.blockPosition();
        for (BlockPos b : BlockPos.betweenClosed(c.offset(-3, -2, -3), c.offset(3, 2, 3)))
            if (p.serverLevel().getBlockState(b).getLightEmission() >= 13) return true;
        return false;
    }

    private static void invade(List<ServerPlayer> ps) {
        invaders.removeIf(z -> !z.isAlive());
        if (invaders.size() > 40) return;
        for (ServerPlayer p : ps) {
            ServerLevel level = p.serverLevel();
            for (int i = 0; i < 2; i++) {
                double x = p.getX() + spread(12), z = p.getZ() + spread(12);
                BlockPos pos = BlockPos.containing(x, p.getY(), z);
                if (!level.getBlockState(pos).isAir() || !level.getBlockState(pos.above()).isAir()) continue;
                Zombie zombie = EntityType.ZOMBIE.create(level);
                if (zombie == null) continue;
                zombie.setBaby(true);
                zombie.moveTo(x, p.getY(), z, 0, 0);
                zombie.getAttribute(Attributes.MOVEMENT_SPEED).addPermanentModifier(new AttributeModifier(
                        Abilities.uid("ev_invader"), "ev_invader", 0.6, AttributeModifier.Operation.MULTIPLY_BASE));
                zombie.setTarget(p);
                level.addFreshEntity(zombie);
                invaders.add(zombie);
            }
        }
    }

    private static final List<MobEffect> POTIONS = List.of(MobEffects.MOVEMENT_SPEED, MobEffects.JUMP,
            MobEffects.REGENERATION, MobEffects.DAMAGE_BOOST, MobEffects.NIGHT_VISION, MobEffects.INVISIBILITY,
            MobEffects.MOVEMENT_SLOWDOWN, MobEffects.WEAKNESS, MobEffects.BLINDNESS, MobEffects.CONFUSION,
            MobEffects.POISON, MobEffects.HUNGER, MobEffects.GLOWING, MobEffects.FIRE_RESISTANCE,
            MobEffects.HEALTH_BOOST, MobEffects.DIG_SPEED, MobEffects.DIG_SLOWDOWN);

    private static MobEffectInstance randomPotion() {
        MobEffect type = POTIONS.get(RANDOM.nextInt(POTIONS.size()));
        boolean harsh = type == MobEffects.BLINDNESS || type == MobEffects.CONFUSION || type == MobEffects.POISON;
        return new MobEffectInstance(type, harsh ? 80 : 160, 1);
    }

    private static void shuffleHotbar(ServerPlayer p) {
        Inventory inv = p.getInventory();
        List<ItemStack> hotbar = new ArrayList<>();
        for (int i = 0; i < 9; i++) hotbar.add(inv.getItem(i).copy());
        Collections.shuffle(hotbar, RANDOM);
        for (int i = 0; i < 9; i++) inv.setItem(i, hotbar.get(i));
    }

    private static final List<SoundEvent> SCARES = List.of(SoundEvents.CREEPER_PRIMED, SoundEvents.ZOMBIE_AMBIENT,
            SoundEvents.SKELETON_AMBIENT, SoundEvents.ENDERMAN_STARE, SoundEvents.ENDERMAN_SCREAM,
            SoundEvents.GHAST_SCREAM, SoundEvents.SPIDER_AMBIENT, SoundEvents.PHANTOM_AMBIENT,
            SoundEvents.WARDEN_NEARBY_CLOSE, SoundEvents.WITCH_AMBIENT);

    private static void scare(ServerPlayer p) {
        p.playNotifySound(SCARES.get(RANDOM.nextInt(SCARES.size())), SoundSource.HOSTILE, 1f,
                0.8f + RANDOM.nextFloat() * 0.4f);
    }

    private static void spawnBoss(ServerPlayer p, MinecraftServer server) {
        ServerLevel level = p.serverLevel();
        Zombie z = EntityType.ZOMBIE.create(level);
        if (z == null) return;
        z.moveTo(p.getX() + 5, p.getY(), p.getZ() + 5, 0, 0);
        z.getAttribute(Attributes.MAX_HEALTH).setBaseValue(300);
        z.getAttribute(Attributes.ATTACK_DAMAGE).setBaseValue(10);
        z.setHealth(300);
        z.setCustomName(Component.literal("Boss Chớp Nhoáng").withStyle(ChatFormatting.RED));
        z.setCustomNameVisible(true);
        z.setPersistenceRequired();
        z.setGlowingTag(true);
        z.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.NETHERITE_HELMET));
        z.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.NETHERITE_SWORD));
        z.setDropChance(EquipmentSlot.HEAD, 0f);
        z.setDropChance(EquipmentSlot.MAINHAND, 0f);
        level.addFreshEntity(z);
        boss = z;
    }

    private static ItemStack foodDrop() {
        return switch (RANDOM.nextInt(5)) {
            case 0 -> new ItemStack(Items.COOKED_BEEF, 4);
            case 1 -> new ItemStack(Items.GOLDEN_CARROT, 4);
            case 2 -> new ItemStack(Items.BREAD, 6);
            case 3 -> new ItemStack(Items.PUMPKIN_PIE, 3);
            default -> new ItemStack(Items.COOKED_SALMON, 4);
        };
    }

    private static void rain(ServerPlayer p, ItemStack stack) {
        ServerLevel level = p.serverLevel();
        level.addFreshEntity(new ItemEntity(level, p.getX() + spread(5), p.getY() + 6, p.getZ() + spread(5), stack));
    }
}
