package vn.wildcard;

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
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.event.entity.living.LivingChangeTargetEvent;
import net.minecraftforge.event.entity.living.LivingDamageEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;

import java.util.*;

/** 10 sự kiện chơi nhóm (số 21 đến 30). Chỉ số bên dưới là số thứ tự tính từ 0 (20 = sự kiện 21). */
final class MoreEvents {
    private static final Random RANDOM = new Random();
    private static final String WAVE_TAG = "wildcard_wave";

    // 21: đèn đỏ, đèn xanh
    private static boolean red;
    private static int lightLeft, graceTicks;
    private static final Map<UUID, Vec3> lastPos = new HashMap<>();
    private static final Map<UUID, Integer> penalty = new HashMap<>();

    // 22: bom khoai tây nóng
    private static UUID bombHolder;
    private static int fuse, passCooldown;

    // 24: chạy đua kho báu
    private static ServerLevel chestLevel;
    private static BlockPos chestPos;
    private static UUID chestWinner;

    // 25: làn sóng xác sống
    private static final List<Mob> wave = new ArrayList<>();
    private static int waveNumber;

    // 26: thi diệt quái
    private static final Map<UUID, Integer> kills = new HashMap<>();

    // 30: quà thần linh
    private static final List<Effect> gifts = new ArrayList<>();

    static void register() {
        var bus = MinecraftForge.EVENT_BUS;
        bus.addListener(MoreEvents::onDeath);
        bus.addListener(MoreEvents::onDamaged);
        bus.addListener(MoreEvents::onAttack);
        bus.addListener(MoreEvents::onTarget);
        bus.addListener(MoreEvents::onUseBlock);
    }

    /** Số sự kiện (bắt đầu từ 1) bị tắt trong config: disabled-events=22,28 */
    static boolean disabled(int index) {
        for (String part : Storage.CONFIG.getProperty("disabled-events", "").split(",")) {
            try {
                if (Integer.parseInt(part.trim()) == index + 1) return true;
            } catch (NumberFormatException ignored) { }
        }
        return false;
    }

    // ---------- Bắt đầu ----------

    static void start(MinecraftServer server, int id, List<ServerPlayer> alive) {
        if (alive.isEmpty()) return;
        switch (id) {
            case 20 -> {
                red = false;
                lightLeft = 4 + RANDOM.nextInt(4);
                graceTicks = 0;
                lastPos.clear();
                penalty.clear();
                announceLight(server);
            }
            case 21 -> startBomb(server, alive);
            case 23 -> startTreasure(server, alive);
            case 24 -> waveNumber = 0;
            case 25 -> kills.clear();
            case 26 -> swapHealth(alive);
            case 27 -> paperArmor(alive, true);
            case 28 -> broadcast(server, "Quái vật ngừng tấn công. Tranh thủ xây, đào và dọn đồ!", ChatFormatting.AQUA);
            case 29 -> startGifts(server);
            default -> { }
        }
    }

    // ---------- Kết thúc ----------

    static void end(MinecraftServer server, int id) {
        switch (id) {
            case 20 -> { lastPos.clear(); penalty.clear(); }
            case 21 -> {
                ServerPlayer holder = holder(server);
                if (holder != null) holder.removeEffect(MobEffects.GLOWING);
                bombHolder = null;
            }
            case 23 -> endTreasure(server);
            case 24 -> {
                for (Mob m : wave) if (m.isAlive()) m.discard();
                wave.clear();
            }
            case 25 -> finishContest(server);
            case 27 -> paperArmor(server.getPlayerList().getPlayers(), false);
            case 29 -> {
                WildcardMod.removeTemp(server, gifts);
                if (!gifts.isEmpty()) broadcast(server, "Quà thần linh đã biến mất.", ChatFormatting.GRAY);
                gifts.clear();
            }
            default -> { }
        }
    }

    // ---------- Mỗi tick ----------

    static void tick(int id, List<ServerPlayer> ps) {
        if (id != 20) return;
        if (red && graceTicks > 0) graceTicks--;
        for (ServerPlayer p : ps) {
            UUID uuid = p.getUUID();
            Vec3 now = p.position();
            Vec3 prev = lastPos.put(uuid, now);
            int cooldown = penalty.getOrDefault(uuid, 0);
            if (cooldown > 0) penalty.put(uuid, cooldown - 1);
            if (!red || graceTicks > 0 || prev == null || cooldown > 0) continue;
            if (p.isCreative() || p.isSpectator() || p.isPassenger()) continue;
            double dx = now.x - prev.x, dz = now.z - prev.z;
            if (dx * dx + dz * dz > 0.0016) {
                p.hurt(p.damageSources().generic(), 2f);
                penalty.put(uuid, 20);
                p.displayClientMessage(Component.literal("Bạn cử động lúc đèn đỏ!").withStyle(ChatFormatting.RED), true);
            }
        }
    }

    // ---------- Mỗi giây ----------

    static void second(MinecraftServer server, int id, List<ServerPlayer> ps, int elapsed) {
        switch (id) {
            case 20 -> {
                if (--lightLeft <= 0) {
                    red = !red;
                    lightLeft = red ? 3 + RANDOM.nextInt(3) : 4 + RANDOM.nextInt(5);
                    graceTicks = 12;
                    announceLight(server);
                }
                String text = red ? "ĐÈN ĐỎ: ĐỨNG YÊN!" : "ĐÈN XANH: CHẠY ĐI!";
                for (ServerPlayer p : ps)
                    p.displayClientMessage(Component.literal(text)
                            .withStyle(red ? ChatFormatting.RED : ChatFormatting.GREEN), true);
            }
            case 21 -> bombSecond(server, ps);
            case 22 -> {
                if (elapsed > 0 && elapsed % 15 == 0) swapInventories(server, ps);
            }
            case 23 -> treasureSecond(ps, elapsed);
            case 24 -> {
                if (elapsed % 15 == 0 && elapsed < 60) spawnWave(server, ps);
            }
            case 25 -> {
                if (elapsed > 0 && elapsed % 30 == 0 && elapsed < 90) ranking(server, false);
            }
            case 27 -> paperArmor(ps, true);
            case 28 -> truce(ps);
            default -> { }
        }
    }

    // ---------- 21: đèn đỏ, đèn xanh ----------

    private static void announceLight(MinecraftServer server) {
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            p.connection.send(new ClientboundSetTitlesAnimationPacket(2, 25, 8));
            p.connection.send(new ClientboundSetSubtitleTextPacket(Component.literal(
                    red ? "Đứng yên, ai cử động bị mất máu" : "Chạy thoải mái").withStyle(ChatFormatting.YELLOW)));
            p.connection.send(new ClientboundSetTitleTextPacket(Component.literal(red ? "ĐÈN ĐỎ" : "ĐÈN XANH")
                    .withStyle(red ? ChatFormatting.RED : ChatFormatting.GREEN)));
            p.playNotifySound(red ? SoundEvents.ANVIL_LAND : SoundEvents.EXPERIENCE_ORB_PICKUP,
                    SoundSource.PLAYERS, 0.8f, 1f);
        }
    }

    // ---------- 22: bom khoai tây nóng ----------

    private static ServerPlayer holder(MinecraftServer server) {
        return bombHolder == null ? null : server.getPlayerList().getPlayer(bombHolder);
    }

    private static void startBomb(MinecraftServer server, List<ServerPlayer> alive) {
        fuse = 20;
        passCooldown = 0;
        ServerPlayer first = alive.get(RANDOM.nextInt(alive.size()));
        bombHolder = first.getUUID();
        broadcast(server, first.getName().getString() + " đang giữ bom! Đánh người khác để chuyền bom đi.",
                ChatFormatting.RED);
    }

    private static void bombSecond(MinecraftServer server, List<ServerPlayer> ps) {
        ServerPlayer h = holder(server);
        if (h == null || !h.isAlive()) {
            h = ps.get(RANDOM.nextInt(ps.size()));
            bombHolder = h.getUUID();
        }
        if (passCooldown > 0) passCooldown--;
        h.addEffect(new MobEffectInstance(MobEffects.GLOWING, 40, 0, true, false, false));
        boolean solo = ps.size() == 1;
        h.displayClientMessage(Component.literal("BOM! Nổ sau " + fuse + " giây - "
                + (solo ? "đánh quái để kéo dài thêm" : "đánh người khác để chuyền bom")).withStyle(ChatFormatting.RED), true);
        if (--fuse <= 0) {
            ServerLevel level = h.serverLevel();
            level.explode(null, h.getX(), h.getY(), h.getZ(), 3f, Level.ExplosionInteraction.NONE);
            broadcast(server, "Bom nổ ở chỗ " + h.getName().getString() + "!", ChatFormatting.GOLD);
            h.removeEffect(MobEffects.GLOWING);
            List<ServerPlayer> others = new ArrayList<>(ps);
            others.remove(h);
            ServerPlayer next = others.isEmpty() ? h : others.get(RANDOM.nextInt(others.size()));
            bombHolder = next.getUUID();
            fuse = 20;
            passCooldown = 2;
            broadcast(server, next.getName().getString() + " nhận quả bom mới!", ChatFormatting.RED);
        } else if (fuse <= 5) {
            h.playNotifySound(SoundEvents.CREEPER_PRIMED, SoundSource.PLAYERS, 0.8f, 1.4f);
        }
    }

    private static void onDamaged(LivingDamageEvent event) {
        if (Events.active() != 21 || event.getEntity().level().isClientSide) return;
        if (!(event.getSource().getEntity() instanceof ServerPlayer attacker)
                || !attacker.getUUID().equals(bombHolder)) return;
        MinecraftServer server = attacker.getServer();
        if (event.getEntity() instanceof ServerPlayer victim && victim != attacker) {
            if (passCooldown > 0) return;
            attacker.removeEffect(MobEffects.GLOWING);
            bombHolder = victim.getUUID();
            passCooldown = 2;
            broadcast(server, attacker.getName().getString() + " chuyền bom cho " + victim.getName().getString() + "!",
                    ChatFormatting.RED);
        } else if (event.getEntity() instanceof Enemy && server.getPlayerList().getPlayerCount() == 1) {
            fuse = Math.min(20, fuse + 5);
        }
    }

    // ---------- 23: hoán đổi hành trang ----------

    private static List<ItemStack> snapshot(ServerPlayer p) {
        Inventory inv = p.getInventory();
        List<ItemStack> all = new ArrayList<>();
        for (ItemStack s : inv.items) all.add(s.copy());
        for (ItemStack s : inv.armor) all.add(s.copy());
        for (ItemStack s : inv.offhand) all.add(s.copy());
        return all;
    }

    private static void restore(ServerPlayer p, List<ItemStack> all) {
        Inventory inv = p.getInventory();
        int i = 0;
        for (int n = 0; n < inv.items.size(); n++) inv.items.set(n, all.get(i++).copy());
        for (int n = 0; n < inv.armor.size(); n++) inv.armor.set(n, all.get(i++).copy());
        for (int n = 0; n < inv.offhand.size(); n++) inv.offhand.set(n, all.get(i++).copy());
        inv.setChanged();
        p.inventoryMenu.broadcastChanges();
        p.containerMenu.broadcastChanges();
    }

    private static void swapInventories(MinecraftServer server, List<ServerPlayer> ps) {
        if (ps.size() >= 2) {
            List<List<ItemStack>> snaps = new ArrayList<>();
            for (ServerPlayer p : ps) snaps.add(snapshot(p));
            for (int i = 0; i < ps.size(); i++) restore(ps.get(i), snaps.get((i + 1) % ps.size()));
            broadcast(server, "Cả nhóm vừa đổi trọn bộ đồ cho nhau!", ChatFormatting.LIGHT_PURPLE);
        } else {
            ServerPlayer p = ps.get(0);
            List<ItemStack> all = snapshot(p);
            List<ItemStack> main = new ArrayList<>(all.subList(0, p.getInventory().items.size()));
            Collections.shuffle(main, RANDOM);
            for (int i = 0; i < main.size(); i++) all.set(i, main.get(i));
            restore(p, all);
            broadcast(server, "Hành trang của bạn bị xáo trộn!", ChatFormatting.LIGHT_PURPLE);
        }
        for (ServerPlayer p : ps) p.playNotifySound(SoundEvents.ENDERMAN_TELEPORT, SoundSource.PLAYERS, 1f, 1f);
    }

    // ---------- 24: chạy đua kho báu ----------

    private static BlockPos findSpot(ServerLevel level, double cx, double cz, int cy, int min, int max) {
        boolean cave = level.dimensionType().hasCeiling();
        for (int attempt = 0; attempt < 40; attempt++) {
            double angle = RANDOM.nextDouble() * Math.PI * 2;
            double dist = min + RANDOM.nextDouble() * (max - min);
            int x = (int) Math.floor(cx + Math.cos(angle) * dist);
            int z = (int) Math.floor(cz + Math.sin(angle) * dist);
            int y;
            if (cave) {
                y = Integer.MIN_VALUE;
                for (int yy = cy + 8; yy > cy - 24; yy--) {
                    BlockPos b = new BlockPos(x, yy, z);
                    if (level.getBlockState(b).isAir() && level.getBlockState(b.above()).isAir()
                            && level.getBlockState(b.below()).isSolid()) {
                        y = yy;
                        break;
                    }
                }
                if (y == Integer.MIN_VALUE) continue;
            } else {
                y = level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z);
            }
            BlockPos pos = new BlockPos(x, y, z);
            BlockState here = level.getBlockState(pos);
            BlockState below = level.getBlockState(pos.below());
            if (here.getFluidState().isEmpty() && here.canBeReplaced() && below.isSolid()
                    && below.getFluidState().isEmpty()) return pos;
        }
        return null;
    }

    private static void startTreasure(MinecraftServer server, List<ServerPlayer> alive) {
        ServerPlayer center = alive.get(RANDOM.nextInt(alive.size()));
        ServerLevel level = center.serverLevel();
        boolean cave = level.dimensionType().hasCeiling();
        BlockPos pos = findSpot(level, center.getX(), center.getZ(), center.getBlockY(), cave ? 25 : 70, cave ? 40 : 90);
        if (pos == null) {
            broadcast(server, "Không tìm được chỗ đặt rương, sự kiện bị hủy.", ChatFormatting.GRAY);
            Events.shorten();
            return;
        }
        level.setBlockAndUpdate(pos, Blocks.CHEST.defaultBlockState());
        if (level.getBlockEntity(pos) instanceof ChestBlockEntity chest) {
            List<ItemStack> loot = new ArrayList<>(List.of(new ItemStack(Items.DIAMOND, 10),
                    new ItemStack(Items.NETHERITE_INGOT, 2), new ItemStack(Items.GOLDEN_APPLE, 6),
                    new ItemStack(Items.ENCHANTED_GOLDEN_APPLE), new ItemStack(Items.TOTEM_OF_UNDYING),
                    new ItemStack(Items.EXPERIENCE_BOTTLE, 32), new ItemStack(Items.ENDER_PEARL, 8),
                    new ItemStack(Items.IRON_INGOT, 24), new ItemStack(Items.COOKED_BEEF, 24)));
            List<Integer> slots = new ArrayList<>();
            for (int i = 0; i < chest.getContainerSize(); i++) slots.add(i);
            Collections.shuffle(slots, RANDOM);
            for (int i = 0; i < loot.size(); i++) chest.setItem(slots.get(i), loot.get(i));
        }
        chestLevel = level;
        chestPos = pos;
        chestWinner = null;
        broadcast(server, "Rương kho báu xuất hiện tại X " + pos.getX() + "  Y " + pos.getY() + "  Z " + pos.getZ()
                + "! Ai tới trước mở rương nhận hết.", ChatFormatting.GOLD);
    }

    private static void treasureSecond(List<ServerPlayer> ps, int elapsed) {
        if (chestLevel == null || chestPos == null) return;
        for (ServerPlayer p : ps) {
            chestLevel.sendParticles(p, ParticleTypes.END_ROD, true, chestPos.getX() + 0.5, chestPos.getY() + 12,
                    chestPos.getZ() + 0.5, 30, 0.1, 12, 0.1, 0.01);
            if (p.level() != chestLevel) {
                p.displayClientMessage(Component.literal("Rương kho báu ở chiều không gian khác").withStyle(ChatFormatting.GOLD), true);
                continue;
            }
            int distance = (int) Math.sqrt(p.blockPosition().distSqr(chestPos));
            p.displayClientMessage(Component.literal("Kho báu cách " + distance + " block  (X " + chestPos.getX()
                    + " Y " + chestPos.getY() + " Z " + chestPos.getZ() + ")").withStyle(ChatFormatting.GOLD), true);
        }
    }

    private static void onUseBlock(PlayerInteractEvent.RightClickBlock event) {
        if (Events.active() != 23 || chestPos == null || chestWinner != null) return;
        if (event.getLevel().isClientSide || !event.getPos().equals(chestPos)) return;
        if (!(event.getEntity() instanceof ServerPlayer p)) return;
        chestWinner = p.getUUID();
        broadcast(p.getServer(), p.getName().getString() + " đã mở được rương kho báu trước tiên!", ChatFormatting.GOLD);
    }

    private static void endTreasure(MinecraftServer server) {
        if (chestLevel != null && chestPos != null && chestLevel.isLoaded(chestPos)) {
            BlockEntity be = chestLevel.getBlockEntity(chestPos);
            boolean leftover = false;
            if (be instanceof ChestBlockEntity chest) {
                leftover = !chest.isEmpty();
                chest.clearContent();
            }
            if (chestLevel.getBlockState(chestPos).is(Blocks.CHEST))
                chestLevel.setBlockAndUpdate(chestPos, Blocks.AIR.defaultBlockState());
            if (leftover) broadcast(server, "Hết giờ! Rương kho báu đã biến mất cùng đồ bên trong.", ChatFormatting.GRAY);
        }
        chestLevel = null;
        chestPos = null;
        chestWinner = null;
    }

    // ---------- 25: làn sóng xác sống ----------

    private static void gear(Mob mob, boolean zombie) {
        mob.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.DIAMOND_HELMET));
        mob.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.DIAMOND_CHESTPLATE));
        mob.setItemSlot(EquipmentSlot.LEGS, new ItemStack(Items.DIAMOND_LEGGINGS));
        mob.setItemSlot(EquipmentSlot.FEET, new ItemStack(Items.DIAMOND_BOOTS));
        mob.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(zombie ? Items.DIAMOND_SWORD : Items.BOW));
        for (EquipmentSlot slot : EquipmentSlot.values()) mob.setDropChance(slot, 0f);
    }

    private static void spawnWave(MinecraftServer server, List<ServerPlayer> ps) {
        wave.removeIf(m -> !m.isAlive());
        waveNumber++;
        for (ServerPlayer p : ps) {
            ServerLevel level = p.serverLevel();
            int zombies = 2, skeletons = 1 + RANDOM.nextInt(2);
            for (int i = 0; i < zombies + skeletons; i++) {
                if (wave.size() >= 30) break;
                BlockPos pos = findSpot(level, p.getX(), p.getZ(), p.getBlockY(), 10, 16);
                if (pos == null) continue;
                boolean zombie = i < zombies;
                Mob mob = zombie ? EntityType.ZOMBIE.create(level) : EntityType.SKELETON.create(level);
                if (mob == null) continue;
                mob.moveTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, RANDOM.nextFloat() * 360f, 0f);
                gear(mob, zombie);
                mob.addTag(WAVE_TAG);
                mob.setPersistenceRequired();
                level.addFreshEntity(mob);
                mob.setTarget(p);
                wave.add(mob);
            }
        }
        broadcast(server, "Đợt " + waveNumber + "/4: xác sống giáp kim cương đang ập tới!", ChatFormatting.DARK_RED);
        for (ServerPlayer p : ps) p.playNotifySound(SoundEvents.ENDER_DRAGON_GROWL, SoundSource.HOSTILE, 0.7f, 0.9f);
    }

    // ---------- 26: thi diệt quái ----------

    private static void onDeath(LivingDeathEvent event) {
        if (Events.active() != 25 || !(event.getEntity() instanceof Enemy)) return;
        if (event.getSource().getEntity() instanceof ServerPlayer p) kills.merge(p.getUUID(), 1, Integer::sum);
    }

    private static void ranking(MinecraftServer server, boolean last) {
        List<Map.Entry<UUID, Integer>> list = new ArrayList<>(kills.entrySet());
        list.sort((a, b) -> b.getValue() - a.getValue());
        if (list.isEmpty()) {
            if (last) broadcast(server, "Không ai hạ được con quái nào.", ChatFormatting.GRAY);
            return;
        }
        broadcast(server, last ? "KẾT QUẢ THI DIỆT QUÁI:" : "Bảng xếp hạng diệt quái:", ChatFormatting.GOLD);
        int rank = 1;
        for (Map.Entry<UUID, Integer> e : list) {
            ServerPlayer p = server.getPlayerList().getPlayer(e.getKey());
            if (p != null && rank <= 5)
                broadcast(server, rank + ". " + p.getName().getString() + ": " + e.getValue() + " quái", ChatFormatting.YELLOW);
            rank++;
        }
    }

    private static void give(ServerPlayer p, ItemStack stack) {
        if (!p.getInventory().add(stack)) p.drop(stack, false);
    }

    private static void finishContest(MinecraftServer server) {
        ranking(server, true);
        int best = 0;
        for (int v : kills.values()) best = Math.max(best, v);
        if (best <= 0) return;
        for (Map.Entry<UUID, Integer> e : kills.entrySet()) {
            if (e.getValue() != best) continue;
            ServerPlayer p = server.getPlayerList().getPlayer(e.getKey());
            if (p == null) continue;
            give(p, new ItemStack(Items.GOLDEN_APPLE, 4));
            give(p, new ItemStack(Items.DIAMOND, 6));
            give(p, new ItemStack(Items.EXPERIENCE_BOTTLE, 16));
            broadcast(server, p.getName().getString() + " thắng và nhận phần thưởng!", ChatFormatting.GREEN);
        }
        kills.clear();
    }

    // ---------- 27: tráo máu ----------

    private static void swapHealth(List<ServerPlayer> alive) {
        int n = alive.size();
        if (n >= 2) {
            List<Float> hp = new ArrayList<>();
            for (ServerPlayer p : alive) hp.add(p.getHealth());
            int shift = 1 + RANDOM.nextInt(n - 1);
            for (int i = 0; i < n; i++) {
                ServerPlayer p = alive.get(i);
                float value = Math.max(1f, Math.min(p.getMaxHealth(), hp.get((i + shift) % n)));
                p.setHealth(value);
                p.sendSystemMessage(Component.literal("Máu của bạn bị tráo, còn " + String.format("%.1f", value / 2)
                        + " tim").withStyle(ChatFormatting.RED));
            }
        } else {
            ServerPlayer p = alive.get(0);
            float value = Math.max(2f, p.getMaxHealth() * (0.3f + RANDOM.nextFloat() * 0.7f));
            p.setHealth(Math.min(p.getMaxHealth(), value));
            p.sendSystemMessage(Component.literal("Máu của bạn bị xáo trộn!").withStyle(ChatFormatting.RED));
        }
    }

    // ---------- 28: giáp giấy ----------

    private static void paperArmor(List<ServerPlayer> ps, boolean on) {
        for (ServerPlayer p : ps) {
            Abilities.modifier(p, Attributes.ARMOR, "ev_paper_armor", on, -1.0, AttributeModifier.Operation.MULTIPLY_TOTAL);
            Abilities.modifier(p, Attributes.ARMOR_TOUGHNESS, "ev_paper_tough", on, -1.0, AttributeModifier.Operation.MULTIPLY_TOTAL);
        }
    }

    // ---------- 29: hưu chiến ----------

    private static void truce(List<ServerPlayer> ps) {
        for (ServerPlayer p : ps)
            for (Mob m : p.serverLevel().getEntitiesOfClass(Mob.class, p.getBoundingBox().inflate(48),
                    e -> e instanceof Enemy && e.getTarget() instanceof Player))
                m.setTarget(null);
    }

    private static void onAttack(LivingAttackEvent event) {
        if (Events.active() != 28 || event.getEntity().level().isClientSide) return;
        if (event.getEntity() instanceof Player && event.getSource().getEntity() instanceof Enemy)
            event.setCanceled(true);
    }

    private static void onTarget(LivingChangeTargetEvent event) {
        if (Events.active() != 28 || event.getEntity().level().isClientSide) return;
        if (event.getEntity() instanceof Enemy && event.getNewTarget() instanceof Player) event.setCanceled(true);
    }

    // ---------- 30: quà thần linh ----------

    private static void startGifts(MinecraftServer server) {
        gifts.clear();
        List<Effect> pool = new ArrayList<>(Catalog.BUFFS.stream().filter(WildcardMod::useful).toList());
        Collections.shuffle(pool, RANDOM);
        for (int i = 0; i < 3 && i < pool.size(); i++) gifts.add(pool.get(i));
        if (gifts.isEmpty()) return;
        WildcardMod.addTemp(server, gifts);
        broadcast(server, "Thần linh ban cho cả nhóm 3 thẻ tạm thời (không có bất lợi):", ChatFormatting.GOLD);
        for (Effect e : gifts) broadcast(server, "+ " + e.name() + ": " + e.desc(), ChatFormatting.GREEN);
    }

    // ---------- Tiện ích ----------

    private static void broadcast(MinecraftServer server, String text, ChatFormatting color) {
        for (ServerPlayer p : server.getPlayerList().getPlayers())
            p.sendSystemMessage(Component.literal(text).withStyle(color));
    }
}
