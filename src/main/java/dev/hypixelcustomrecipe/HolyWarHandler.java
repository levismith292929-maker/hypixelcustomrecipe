package dev.hypixelcustomrecipe;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.BossEvent;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.Display.ItemDisplay;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.item.component.ResolvableProfile;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.level.Level;

import java.nio.charset.StandardCharsets;
import java.util.*;

public final class HolyWarHandler {
    private static final Set<UUID> CRUSADERS = new HashSet<>();
    private static final Set<UUID> TRIBUTES = new HashSet<>();
    private static final Map<ServerLevel, WarState> ACTIVE = new HashMap<>();
    private static final Map<UUID, SwordProjectile> SWORD_PROJECTILES = new HashMap<>();

    private static final class SwordProjectile {
        final ItemDisplay display;
        final UUID shooter;
        final UUID target;
        final Vec3 velocity;
        int age;
        SwordProjectile(ItemDisplay display, UUID shooter, UUID target, Vec3 velocity) {
            this.display = display; this.shooter = shooter; this.target = target; this.velocity = velocity;
        }
    }
    public static final Item HOLY_ALLOY = registerHolyAlloy();
    public static final Item WAR_HORN = registerWarHorn();

    private static final class WarState {
        final ServerPlayer caller;
        final ServerBossEvent bar = new ServerBossEvent(
                UUID.randomUUID(), Component.literal("Holy War").withStyle(ChatFormatting.GOLD),
                BossEvent.BossBarColor.YELLOW, BossEvent.BossBarOverlay.PROGRESS);
        int wave = 0;
        int delay = 0;
        final Set<UUID> enemies = new HashSet<>();
        WarState(ServerPlayer caller) { this.caller = caller; bar.addPlayer(caller); }
    }

    private HolyWarHandler() {}

    private static Item registerHolyAlloy() {
        String value = "eyJ0ZXh0dXJlcyI6eyJTS0lOIjp7InVybCI6Imh0dHA6Ly90ZXh0dXJlcy5taW5lY3JhZnQubmV0L3RleHR1cmUvMzhhNDY1MGVlM2I3NDU5NDExMjQyNjAwNDI0NmRmNTMxZTJjNjhiNmNhNDdjYWI4ZmUyMzIzYjk3OTBhMWE1ZSJ9fX0=";
        var property = new com.mojang.authlib.properties.Property("textures", value);
        var map = new com.mojang.authlib.properties.PropertyMap(com.google.common.collect.ImmutableMultimap.of("textures", property));
        var profile = new com.mojang.authlib.GameProfile(UUID.nameUUIDFromBytes("hypixel:holy_alloy".getBytes(StandardCharsets.UTF_8)), "Holy Alloy", map);
        ResourceKey<Item> key = ResourceKey.create(Registries.ITEM, Identifier.fromNamespaceAndPath("hypixel", "holy_alloy"));
        Item.Properties props = new Item.Properties().setId(key).stacksTo(64)
                .component(DataComponents.CUSTOM_NAME, Component.literal("Ironblock with Golden Rim").withStyle(s -> s.withColor(ChatFormatting.GOLD).withBold(true).withUnderlined(true).withItalic(false)))
                .component(DataComponents.PROFILE, ResolvableProfile.createResolved(profile))
                .component(DataComponents.LORE, new ItemLore(List.of(
                        Component.literal("Custom Head ID: 38494").withStyle(ChatFormatting.GRAY),
                        Component.literal("www.minecraft-heads.com").withStyle(ChatFormatting.BLUE))));
        Item item = new eu.pb4.polymer.core.api.item.SimplePolymerItem(props, Items.PLAYER_HEAD) {
            @Override public void modifyBasePolymerItemStack(ItemStack out, ItemStack stack,
                    net.fabricmc.fabric.api.networking.v1.context.PacketContext context, net.minecraft.core.HolderLookup.Provider lookup) {
                var p = stack.get(DataComponents.PROFILE); if (p != null) out.set(DataComponents.PROFILE, p);
            }
        };
        return Registry.register(BuiltInRegistries.ITEM, key, item);
    }

    private static Item registerWarHorn() {
        ResourceKey<Item> key = ResourceKey.create(Registries.ITEM, Identifier.fromNamespaceAndPath("hypixel", "war_horn"));
        Item item = new eu.pb4.polymer.core.api.item.SimplePolymerItem(new Item.Properties().setId(key).stacksTo(1)
                .component(DataComponents.ITEM_MODEL, Identifier.fromNamespaceAndPath("hypixel", "war_horn"))
                .component(DataComponents.CUSTOM_NAME, Component.literal("War Horn").withStyle(s -> s.withColor(ChatFormatting.GOLD).withItalic(false)))
                .component(DataComponents.LORE, new ItemLore(List.of(Component.literal("Right-click to begin a Holy War.").withStyle(ChatFormatting.GRAY)))),
                Items.GOAT_HORN) {
            @Override public void modifyBasePolymerItemStack(ItemStack out, ItemStack stack,
                    net.fabricmc.fabric.api.networking.v1.context.PacketContext context,
                    net.minecraft.core.HolderLookup.Provider lookup) {
                super.modifyBasePolymerItemStack(out, stack, context, lookup);
                out.set(DataComponents.ITEM_MODEL, Identifier.fromNamespaceAndPath("hypixel", "war_horn"));
            }
            @Override public InteractionResult use(Level level,
                    net.minecraft.world.entity.player.Player player, net.minecraft.world.InteractionHand hand) {
                ItemStack stack = player.getItemInHand(hand);
                if (!level.isClientSide() && player instanceof ServerPlayer serverPlayer) {
                    start(serverPlayer);
                    if (!serverPlayer.getAbilities().instabuild) stack.shrink(1);
                }
                return InteractionResult.SUCCESS;
            }
        };
        return Registry.register(BuiltInRegistries.ITEM, key, item);
    }

    public static void initialize() {
        ServerTickEvents.END_SERVER_TICK.register(HolyWarHandler::tick);
        ServerLivingEntityEvents.AFTER_DEATH.register((entity, source) -> {
            UUID id = entity.getUUID();
            boolean crusader = CRUSADERS.remove(id);
            boolean tribute = TRIBUTES.remove(id);
            if (crusader || tribute) {
                for (WarState state : ACTIVE.values()) state.enemies.remove(id);
                if (crusader && entity.level() instanceof ServerLevel level
                        && level.getRandom().nextFloat() < 0.10F) {
                    level.addFreshEntity(new ItemEntity(level, entity.getX(), entity.getY() + 0.4,
                            entity.getZ(), new ItemStack(HOLY_ALLOY)));
                }
            }
        });
    }

    public static float capDamage(LivingEntity target, float amount) {
        if (TRIBUTES.contains(target.getUUID())) return Math.min(amount, target.getMaxHealth() * 0.40F);
        if (CRUSADERS.contains(target.getUUID())) return Math.min(amount, target.getMaxHealth() / 3.0F);
        return amount;
    }

    public static boolean isHolyEnemy(LivingEntity target) {
        return CRUSADERS.contains(target.getUUID()) || TRIBUTES.contains(target.getUUID());
    }

    private static void start(ServerPlayer player) {
        ServerLevel level = (ServerLevel) player.level();
        if (ACTIVE.containsKey(level)) {
            player.sendSystemMessage(Component.literal("A Holy War is already active in this dimension.").withStyle(ChatFormatting.RED), true);
            return;
        }
        WarState state = new WarState(player);
        ACTIVE.put(level, state);
        player.sendSystemMessage(Component.literal("The Holy War has begun!").withStyle(ChatFormatting.GOLD), false);
        level.playSound(null, player.blockPosition(), SoundEvents.RAID_HORN.value(), SoundSource.PLAYERS, 1.0F, 1.0F);
        spawnWave(level, state, 1);
    }

    private static void tick(MinecraftServer server) {
        Iterator<Map.Entry<ServerLevel, WarState>> iterator = ACTIVE.entrySet().iterator();
        while (iterator.hasNext()) {
            var entry = iterator.next();
            ServerLevel level = entry.getKey();
            WarState state = entry.getValue();
            state.enemies.removeIf(id -> level.getEntity(id) == null || !level.getEntity(id).isAlive());
            // Crusaders periodically launch a visible, spinning iron sword display.
            for (UUID enemyId : state.enemies) {
                Entity found = level.getEntity(enemyId);
                if (!(found instanceof Zombie crusader) || crusader.tickCount % 100 != 0
                        || !(crusader.getTarget() instanceof ServerPlayer victim)
                        || !victim.isAlive() || crusader.distanceToSqr(victim) > 24.0D * 24.0D) continue;
                launchSword(level, crusader, victim);
            }
            tickSwordProjectiles(level);
            if (state.enemies.isEmpty()) {
                if (state.wave >= 4) {
                    state.bar.removeAllPlayers();
                    if (state.caller.isAlive()) state.caller.sendSystemMessage(
                            Component.literal("Holy War complete!").withStyle(ChatFormatting.GREEN), false);
                    iterator.remove();
                    continue;
                }
                if (++state.delay >= 600) {
                    state.delay = 0;
                    spawnWave(level, state, state.wave + 1);
                }
            }
            state.bar.setName(Component.literal("Holy War - Wave " + state.wave + "/4 | Enemies: " + state.enemies.size())
                    .withStyle(ChatFormatting.GOLD));
            state.bar.setProgress(state.enemies.isEmpty() ? 0.0F : 1.0F);
            if (state.caller.isAlive() && !state.bar.getPlayers().contains(state.caller)) state.bar.addPlayer(state.caller);
        }
    }


    private static void launchSword(ServerLevel level, Zombie shooter, ServerPlayer target) {
        ItemDisplay display = EntityTypes.ITEM_DISPLAY.create(level, EntitySpawnReason.TRIGGERED);
        if (display == null) return;
        display.setItemStack(new ItemStack(Items.IRON_SWORD));
        display.setNoGravity(true);
        display.setInvulnerable(true);
        display.setPos(shooter.getX(), shooter.getY() + 1.0, shooter.getZ());
        display.setYRot(shooter.getYRot());
        display.setXRot(-20.0F);
        if (!level.addFreshEntity(display)) return;
        Vec3 aim = target.position().add(0.0, target.getBbHeight() * 0.45, 0.0)
                .subtract(display.position()).normalize();
        SWORD_PROJECTILES.put(display.getUUID(),
                new SwordProjectile(display, shooter.getUUID(), target.getUUID(), aim.scale(0.75)));
        level.playSound(null, shooter.blockPosition(), SoundEvents.TRIDENT_THROW.value(),
                SoundSource.HOSTILE, 0.55F, 1.25F);
        target.sendSystemMessage(Component.literal("A Holy Crusader hurled an iron sword at you!")
                .withStyle(ChatFormatting.RED), true);
    }

    private static void tickSwordProjectiles(ServerLevel level) {
        Iterator<Map.Entry<UUID, SwordProjectile>> iterator = SWORD_PROJECTILES.entrySet().iterator();
        while (iterator.hasNext()) {
            SwordProjectile projectile = iterator.next().getValue();
            ItemDisplay display = projectile.display;
            if (!display.isAlive() || ++projectile.age > 50) {
                display.discard();
                iterator.remove();
                continue;
            }
            display.setPos(display.position().add(projectile.velocity));
            display.setYRot(display.getYRot() + 48.0F);
            display.setXRot(display.getXRot() + 31.0F);
            Entity targetEntity = level.getEntity(projectile.target);
            if (targetEntity instanceof ServerPlayer victim && victim.isAlive()
                    && display.distanceToSqr(victim.getX(), victim.getY() + victim.getBbHeight() * 0.45,
                            victim.getZ()) < 1.35D * 1.35D) {
                Entity sourceEntity = level.getEntity(projectile.shooter);
                if (sourceEntity instanceof Zombie shooter) {
                    double maxHealth = SkyblockPlayerState.get(victim).maximumHealth();
                    victim.hurtServer(level, level.damageSources().mobAttack(shooter),
                            (float) (maxHealth * 0.10D));
                }
                level.playSound(null, victim.blockPosition(), SoundEvents.IRON_GOLEM_HURT,
                        SoundSource.HOSTILE, 0.5F, 1.4F);
                display.discard();
                iterator.remove();
            }
        }
    }

    private static void spawnWave(ServerLevel level, WarState state, int wave) {
        state.wave = wave;
        int count = switch (wave) { case 1 -> 5; case 2 -> 10; case 3 -> 25; default -> 1; };
        for (int i = 0; i < count; i++) {
            Zombie mob = EntityTypes.ZOMBIE.create(level, EntitySpawnReason.EVENT);
            if (mob == null) continue;
            double angle = (Math.PI * 2.0 * i / count) + level.getRandom().nextDouble() * 0.2;
            double radius = 7.0 + level.getRandom().nextDouble() * 5.0;
            mob.setPos(state.caller.getX() + Math.cos(angle) * radius, state.caller.getY(),
                    state.caller.getZ() + Math.sin(angle) * radius);
            boolean tribute = wave == 4;
            double baseHealth = 20.0 * (tribute ? 20.0 : 80.0);
            mob.getAttribute(Attributes.MAX_HEALTH).setBaseValue(baseHealth);
            mob.setHealth((float) baseHealth);
            mob.getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(0.345);
            mob.getAttribute(Attributes.ATTACK_DAMAGE).setBaseValue(20.0);
            if (tribute) {
                mob.getAttribute(Attributes.SCALE).setBaseValue(3.0);
                TRIBUTES.add(mob.getUUID());
                mob.setCustomName(Component.literal("Holy Tribute").withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD));
            } else {
                CRUSADERS.add(mob.getUUID());
                mob.setCustomName(Component.literal("Holy Crusader").withStyle(ChatFormatting.YELLOW, ChatFormatting.BOLD));
            }
            mob.setCustomNameVisible(true);
            mob.setItemSlot(EquipmentSlot.HEAD, new ItemStack(ModArmorItems.get("knight_helmet") == null ? Items.IRON_HELMET : ModArmorItems.get("knight_helmet")));
            mob.setItemSlot(EquipmentSlot.CHEST, new ItemStack(ModArmorItems.get("knight_chestplate") == null ? Items.IRON_CHESTPLATE : ModArmorItems.get("knight_chestplate")));
            mob.setItemSlot(EquipmentSlot.LEGS, new ItemStack(ModArmorItems.get("knight_leggings") == null ? Items.IRON_LEGGINGS : ModArmorItems.get("knight_leggings")));
            mob.setItemSlot(EquipmentSlot.FEET, new ItemStack(ModArmorItems.get("knight_boots") == null ? Items.IRON_BOOTS : ModArmorItems.get("knight_boots")));
            mob.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.IRON_SWORD));
            for (EquipmentSlot slot : EquipmentSlot.values()) mob.setDropChance(slot, 0.0F);
            level.addFreshEntity(mob);
            state.enemies.add(mob.getUUID());
        }
        state.bar.setName(Component.literal("Holy War - Wave " + wave + "/4 | Enemies: " + state.enemies.size())
                .withStyle(ChatFormatting.GOLD));
        state.bar.setProgress(1.0F);
        state.delay = 0;
    }
}
