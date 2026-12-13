package vn.wildcard;

import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.Wolf;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.boss.wither.WitherBoss;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.monster.warden.Warden;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import java.nio.charset.StandardCharsets;
import java.util.*;

/** Kỹ năng của 15 thẻ điên khùng. */
final class Abilities {
    private static final Random RANDOM = new Random();
    private static final String FROZEN = "wildcard_frozen";

    private record Task(long at, Runnable run) {}
    private static final List<Task> TASKS = new ArrayList<>();
    private static final Set<Mob> STOPPED = new HashSet<>();
    private static final Set<Wolf> WOLVES = new HashSet<>();
    private static long now;

    static void later(int ticks, Runnable run) { TASKS.add(new Task(now + ticks, run)); }

    static void runTasks() {
        now++;
        List<Task> due = TASKS.stream().filter(t -> t.at() <= now).toList();
        TASKS.removeAll(due);
        due.forEach(t -> t.run().run());
    }

    /** Trước khi tắt server: thả quái đang đứng yên, xóa sói triệu hồi. */
    static void shutdown() {
        STOPPED.forEach(Abilities::release);
        WOLVES.forEach(Wolf::discard);
        STOPPED.clear();
        WOLVES.clear();
        TASKS.clear();
    }

    private static void release(Mob m) {
        m.setNoAi(false);
        m.removeTag(FROZEN);
    }

    static void register() {
        MinecraftForge.EVENT_BUS.addListener(Abilities::onJoin);
        MinecraftForge.EVENT_BUS.addListener(Abilities::onKill);
        MinecraftForge.EVENT_BUS.addListener(Abilities::onBreak);
    }

    private static void onJoin(EntityJoinLevelEvent event) {
        if (event.getLevel().isClientSide) return;
        if (event.getEntity() instanceof Mob m && m.getTags().contains(FROZEN) && !STOPPED.contains(m)) release(m);
    }

    /** Bàn tay vàng: quái bị người chơi hạ có 15% rơi gấp 5 lần đồ. */
    private static void onKill(LivingDeathEvent event) {
        LivingEntity entity = event.getEntity();
        if (!(entity instanceof Enemy) || !(event.getSource().getEntity() instanceof ServerPlayer)
                || !WildcardMod.has(Stat.GOLDEN) || RANDOM.nextInt(100) >= 15) return;
        if (!(entity.level() instanceof ServerLevel level)) return;
        var box = entity.getBoundingBox().inflate(2);
        later(1, () -> {
            for (ItemEntity item : level.getEntitiesOfClass(ItemEntity.class, box, i -> i.getAge() <= 3))
                for (int n = 0; n < 4; n++)
                    level.addFreshEntity(new ItemEntity(level, item.getX(), item.getY(), item.getZ(),
                            item.getItem().copy()));
        });
    }

    /** Thợ đào dây chuyền: khối đầu bị phá xong thì sập cả mạch. */
    private static void onBreak(BlockEvent.BreakEvent event) {
        if (!(event.getPlayer() instanceof ServerPlayer p) || !WildcardMod.has(Stat.VEIN)) return;
        BlockState state = event.getState();
        if (!isVein(state) || !(p.isCreative() || p.hasCorrectToolForDrops(state))) return;
        BlockPos pos = event.getPos();
        Block block = state.getBlock();
        later(1, () -> mineVein(p, pos, block));
    }

    private static boolean isVein(BlockState state) {
        String name = BuiltInRegistries.BLOCK.getKey(state.getBlock()).getPath();
        return state.is(BlockTags.LOGS) || name.endsWith("_ore") || name.equals("ancient_debris");
    }

    private static void mineVein(ServerPlayer p, BlockPos start, Block block) {
        ServerLevel level = p.serverLevel();
        Deque<BlockPos> queue = new ArrayDeque<>(List.of(start));
        int broken = 0;
        while (!queue.isEmpty() && broken < 64) {
            BlockPos center = queue.poll();
            for (BlockPos near : BlockPos.betweenClosed(center.offset(-1, -1, -1), center.offset(1, 1, 1))) {
                BlockState state = level.getBlockState(near);
                if (broken >= 64 || !state.is(block)) continue;
                BlockPos pos = near.immutable();
                if (!p.isCreative())
                    Block.dropResources(state, level, pos, level.getBlockEntity(pos), p, p.getMainHandItem());
                level.destroyBlock(pos, false, p);
                queue.add(pos);
                broken++;
            }
        }
    }

    // ---------- Khi gây / nhận sát thương (xử lý ở tick sau để không lồng sát thương) ----------

    static void afterDamage(LivingEntity victim, DamageSource source) {
        if (source.getEntity() instanceof ServerPlayer p && p != victim) {
            if (source.is(DamageTypes.PLAYER_ATTACK)) melee(p, victim);
            if (source.is(DamageTypes.ARROW) && WildcardMod.has(Stat.SWAP)) later(1, () -> swap(p, victim));
        }
        if (victim instanceof ServerPlayer p && source.getEntity() instanceof LivingEntity enemy && enemy != p) {
            WildcardMod.Data d = WildcardMod.data(p);
            long time = System.currentTimeMillis();
            if (WildcardMod.has(Stat.WOLVES) && time >= d.wolvesReadyAt) {
                d.wolvesReadyAt = time + 30_000;
                later(1, () -> summonWolves(p, enemy));
            }
            if (WildcardMod.has(Stat.TIME_STOP) && time >= d.timeReadyAt && p.getHealth() < p.getMaxHealth() * 0.3f) {
                d.timeReadyAt = time + 60_000;
                later(1, () -> stopTime(p));
            }
        }
    }

    private static void melee(ServerPlayer p, LivingEntity victim) {
        if (WildcardMod.has(Stat.SUPER_PUNCH) && p.getMainHandItem().isEmpty()) {
            Vec3 look = p.getLookAngle();
            later(1, () -> {
                victim.push(look.x * 3, 0.9, look.z * 3);
                victim.hurtMarked = true;
            });
        }
        if (WildcardMod.has(Stat.THUNDER) && RANDOM.nextInt(100) < 20) later(1, () -> lightning(p, victim));
        if (WildcardMod.has(Stat.GAMBLE)) {
            int roll = RANDOM.nextInt(100);
            boolean immune = victim instanceof Player || victim instanceof EnderDragon
                    || victim instanceof WitherBoss || victim instanceof Warden;
            if (roll < 3 && !immune) later(1, victim::kill);
            else if (roll >= 97) later(1, () -> {
                p.setHealth(Math.max(1, p.getHealth() / 2));
                p.playNotifySound(SoundEvents.WITHER_HURT, SoundSource.PLAYERS, 1f, 1f);
            });
        }
    }

    private static void lightning(ServerPlayer p, LivingEntity victim) {
        if (!(victim.level() instanceof ServerLevel level)) return;
        LightningBolt bolt = EntityType.LIGHTNING_BOLT.create(level);
        if (bolt == null) return;
        bolt.moveTo(victim.position());
        bolt.setVisualOnly(true);
        level.addFreshEntity(bolt);
        victim.invulnerableTime = 0;
        victim.hurt(p.damageSources().lightningBolt(), 8f);
    }

    private static void swap(ServerPlayer p, LivingEntity victim) {
        if (!p.isAlive() || !victim.isAlive() || victim.level() != p.level()) return;
        Vec3 a = p.position(), b = victim.position();
        p.teleportTo(b.x, b.y, b.z);
        tp(victim, a.x, a.y, a.z);
        p.playNotifySound(SoundEvents.ENDERMAN_TELEPORT, SoundSource.PLAYERS, 1f, 1f);
    }

    private static void summonWolves(ServerPlayer p, LivingEntity enemy) {
        ServerLevel level = p.serverLevel();
        for (int i = 0; i < 3; i++) {
            Wolf wolf = EntityType.WOLF.create(level);
            if (wolf == null) return;
            wolf.moveTo(p.getX() + i - 1, p.getY(), p.getZ() + 1, 0, 0);
            wolf.tame(p);
            wolf.setTarget(enemy);
            level.addFreshEntity(wolf);
            WOLVES.add(wolf);
            later(400, () -> {
                wolf.discard();
                WOLVES.remove(wolf);
            });
        }
    }

    private static void stopTime(ServerPlayer p) {
        ServerLevel level = p.serverLevel();
        for (Mob m : level.getEntitiesOfClass(Mob.class, p.getBoundingBox().inflate(15), m -> m instanceof Enemy)) {
            if (m.isNoAi()) continue;
            m.setNoAi(true);
            m.addTag(FROZEN);
            STOPPED.add(m);
            later(100, () -> {
                release(m);
                STOPPED.remove(m);
            });
        }
        p.playNotifySound(SoundEvents.BELL_RESONATE, SoundSource.PLAYERS, 1f, 0.6f);
    }

    // ---------- Mỗi tick ----------

    static void tick(ServerPlayer p, WildcardMod.Data d, boolean second) {
        boolean sneak = p.isShiftKeyDown();
        boolean ground = p.onGround();
        ServerLevel level = p.serverLevel();

        if (WildcardMod.has(Stat.BOMB_EGG) && sneak && !d.wasSneaking
                && System.currentTimeMillis() >= d.bombReadyAt) {
            d.bombReadyAt = System.currentTimeMillis() + 20_000;
            layBomb(p, level);
        }

        // Chân lò xo điên: gồng 2 giây, nhảy trong vòng nửa giây sau đó cũng được
        if (WildcardMod.has(Stat.SUPER_JUMP)) {
            d.sneakTicks = sneak && ground ? d.sneakTicks + 1 : 0;
            if (d.sneakTicks >= 40) {
                d.charge = 10;
                d.chargeY = p.getY();
                level.sendParticles(ParticleTypes.CLOUD, p.getX(), p.getY(), p.getZ(), 2, 0.3, 0, 0.3, 0);
            } else if (d.charge > 0) {
                d.charge--;
                if (!ground && p.getY() > d.chargeY + 0.1) {
                    d.charge = 0;
                    d.noFall = true;
                    d.airTicks = 0;
                    Vec3 v = p.getDeltaMovement();
                    p.setDeltaMovement(v.x, 1.7, v.z);
                    p.hurtMarked = true;
                }
            }
        }
        if (d.noFall && ++d.airTicks > 20 && (ground || p.isInWater())) d.noFall = false;

        // Siêu nhân bay
        if (WildcardMod.has(Stat.GLIDE) && sneak && !ground && !p.isInWater() && !p.getAbilities().flying
                && (d.gliding || p.fallDistance > 2)) {
            d.gliding = true;
            Vec3 look = p.getLookAngle();
            p.setDeltaMovement(look.x * 0.8, -0.15, look.z * 0.8);
            p.hurtMarked = true;
            p.fallDistance = 0;
            p.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, 10, 0, true, false, false));
        } else {
            d.gliding = false;
        }

        // Thiên thạch giáng thế
        if (p.isInWater() || p.getAbilities().flying) d.maxFall = 0;
        else if (!ground) d.maxFall = Math.max(d.maxFall, p.fallDistance);
        else {
            if (d.maxFall >= 8 && WildcardMod.has(Stat.METEOR))
                level.explode(p, p.getX(), p.getY(), p.getZ(),
                        Math.min(8f, 2 + d.maxFall / 5), Level.ExplosionInteraction.NONE);
            d.maxFall = 0;
        }

        if (WildcardMod.has(Stat.MAGNET) && now % 2 == 0) {
            var box = p.getBoundingBox().inflate(10);
            for (ItemEntity item : level.getEntitiesOfClass(ItemEntity.class, box, i -> !i.hasPickUpDelay()))
                item.moveTo(p.getX(), p.getY(), p.getZ());
            for (ExperienceOrb orb : level.getEntitiesOfClass(ExperienceOrb.class, box))
                orb.moveTo(p.getX(), p.getY(), p.getZ());
        }

        if (second && WildcardMod.has(Stat.GIFT) && --d.giftIn <= 0) {
            d.giftIn = 180;
            dropGift(p, level);
        }

        tickGiant(p, d, second);
        d.wasSneaking = sneak;
    }

    private static void layBomb(ServerPlayer p, ServerLevel level) {
        ItemEntity egg = new ItemEntity(level, p.getX(), p.getY() + 0.2, p.getZ(), new ItemStack(Items.EGG));
        egg.setPickUpDelay(200);
        level.addFreshEntity(egg);
        p.playNotifySound(SoundEvents.CHICKEN_EGG, SoundSource.PLAYERS, 1f, 1f);
        later(40, () -> {
            if (egg.isRemoved()) return;
            egg.discard();
            level.explode(p, egg.getX(), egg.getY(), egg.getZ(), 3f, Level.ExplosionInteraction.NONE);
        });
    }

    private static ItemStack randomLoot() {
        return switch (RANDOM.nextInt(10)) {
            case 0 -> new ItemStack(Items.DIAMOND, 1 + RANDOM.nextInt(3));
            case 1 -> new ItemStack(Items.GOLDEN_APPLE, 2);
            case 2 -> new ItemStack(Items.ENDER_PEARL, 4);
            case 3 -> new ItemStack(Items.TNT, 8);
            case 4 -> new ItemStack(Items.IRON_INGOT, 8);
            case 5 -> new ItemStack(Items.COOKED_BEEF, 16);
            case 6 -> new ItemStack(Items.ARROW, 32);
            case 7 -> new ItemStack(Items.EXPERIENCE_BOTTLE, 16);
            case 8 -> new ItemStack(Items.TOTEM_OF_UNDYING);
            default -> new ItemStack(Items.DIRT, 64);
        };
    }

    private static void dropGift(ServerPlayer p, ServerLevel level) {
        BlockPos pos = p.blockPosition().relative(p.getDirection(), 2);
        if (level.getBlockState(pos).canBeReplaced() && level.setBlockAndUpdate(pos, Blocks.CHEST.defaultBlockState())
                && level.getBlockEntity(pos) instanceof ChestBlockEntity chest) {
            for (int slot : new int[]{11, 13, 15}) chest.setItem(slot, randomLoot());
        } else {
            level.addFreshEntity(new ItemEntity(level, p.getX(), p.getY() + 3, p.getZ(), randomLoot()));
        }
        level.sendParticles(ParticleTypes.END_ROD, pos.getX() + 0.5, pos.getY() + 4, pos.getZ() + 0.5,
                80, 0.1, 2, 0.1, 0.01);
        p.playNotifySound(SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 1f, 0.7f);
    }

    private static void tickGiant(ServerPlayer p, WildcardMod.Data d, boolean second) {
        boolean has = WildcardMod.has(Stat.GIANT_FORM);
        if (second && d.giantLeft > 0) d.giantLeft--;
        else if (second && has && --d.giantIn <= 0) {
            d.giantIn = 300;
            d.giantLeft = 20;
            giant(p, true);
            p.setHealth(p.getMaxHealth());
            p.playNotifySound(SoundEvents.ENDER_DRAGON_GROWL, SoundSource.PLAYERS, 1f, 0.8f);
            return;
        }
        // Hết giờ, bị reset, hoặc vừa vào lại game
        if (!has) d.giantLeft = 0;
        if (d.giantLeft == 0) giant(p, false);
    }

    private static void giant(ServerPlayer p, boolean on) {
        modifier(p, Attributes.KNOCKBACK_RESISTANCE, "giant_knockback", on, 1.0, AttributeModifier.Operation.ADDITION);
        modifier(p, Attributes.MAX_HEALTH, "giant_health", on, 20, AttributeModifier.Operation.ADDITION);
        modifier(p, Attributes.ATTACK_DAMAGE, "giant_attack", on, 1.0, AttributeModifier.Operation.MULTIPLY_BASE);
        if (p.getHealth() > p.getMaxHealth()) p.setHealth(p.getMaxHealth());
    }

    /** Gắn / gỡ một modifier tạm thời (khóa theo tên để không bị cộng chồng). */
    static void modifier(LivingEntity e, Attribute a, String name, boolean on, double value,
                         AttributeModifier.Operation op) {
        AttributeInstance inst = e.getAttribute(a);
        if (inst == null) return;
        UUID id = uid(name);
        if (!on) inst.removeModifier(id);
        else if (inst.getModifier(id) == null) inst.addTransientModifier(new AttributeModifier(id, name, value, op));
    }

    static UUID uid(String name) {
        return UUID.nameUUIDFromBytes(("wildcard:" + name).getBytes(StandardCharsets.UTF_8));
    }

    /** Dịch chuyển: người chơi dùng teleportTo, thực thể khác dùng moveTo. */
    static void tp(Entity e, double x, double y, double z) {
        if (e instanceof ServerPlayer sp) sp.teleportTo(x, y, z);
        else e.moveTo(x, y, z);
    }
}
