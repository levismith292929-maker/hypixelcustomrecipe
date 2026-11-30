package dev.hypixelcustomrecipe;

import com.mojang.math.Transformation;
import dev.hypixelcustomrecipe.entity.puppet.PuppetEntities;
import dev.hypixelcustomrecipe.entity.puppet.PuppetEntity;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.BossEvent;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.Level;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.item.component.ResolvableProfile;
import com.mojang.authlib.GameProfile;
import com.mojang.authlib.properties.Property;
import com.mojang.authlib.properties.PropertyMap;
import com.google.common.collect.ImmutableMultimap;
import java.nio.charset.StandardCharsets;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.*;

public final class PuppetEncounter {
    private static final String PUPPETEER_TEXTURE = "eyJ0ZXh0dXJlcyI6eyJTS0lOIjp7InVybCI6Imh0dHA6Ly90ZXh0dXJlcy5taW5lY3JhZnQubmV0L3RleHR1cmUvZGM1YWZmNjlhNjk5ODkyOTQ3OTY5YzczNWY3MzA2ZDE4YWNiMDYxNzUxNWNjN2I0NDkxNGNkMTZkODgyMGQ1MiJ9fX0=";
    public static final Item PUPPETEER_SUMMON = registerPuppeteerSummon();

    private static Item registerPuppeteerSummon() {
        ResourceKey<Item> key = ResourceKey.create(Registries.ITEM,
                Identifier.fromNamespaceAndPath("hypixel", "puppeteer_summon"));
        Property texture = new Property("textures", PUPPETEER_TEXTURE);
        PropertyMap properties = new PropertyMap(ImmutableMultimap.of("textures", texture));
        GameProfile profile = new GameProfile(UUID.nameUUIDFromBytes("hypixel:puppeteer_summon".getBytes(StandardCharsets.UTF_8)),
                "Puppeteer", properties);
        Item.Properties itemProperties = new Item.Properties().setId(key).stacksTo(1)
                .component(DataComponents.CUSTOM_NAME, Component.literal("Voodoo Doll").withStyle(s -> s
                        .withColor(ChatFormatting.GOLD).withUnderlined(true).withBold(true).withItalic(false)))
                .component(DataComponents.LORE, new ItemLore(List.of(
                        Component.literal("Custom Head ID: 23599").withStyle(s -> s.withColor(ChatFormatting.GRAY).withItalic(false)),
                        Component.literal("www.minecraft-heads.com").withStyle(s -> s.withColor(ChatFormatting.BLUE).withItalic(false)),
                        Component.literal("Right-click to summon the Puppeteer.").withStyle(ChatFormatting.DARK_PURPLE))))
                .component(DataComponents.PROFILE, ResolvableProfile.createResolved(profile));
        Item item = new net.minecraft.world.item.PlayerHeadItem(net.minecraft.world.level.block.Blocks.PLAYER_HEAD, net.minecraft.world.level.block.Blocks.PLAYER_WALL_HEAD, itemProperties) {
            @Override
            public InteractionResult use(net.minecraft.world.level.Level world, Player player,
                                          net.minecraft.world.InteractionHand hand) {
                if (!world.isClientSide() && player instanceof ServerPlayer serverPlayer) {
                    if (summonForTesting(serverPlayer)) {
                        if (!serverPlayer.getAbilities().instabuild) serverPlayer.getItemInHand(hand).shrink(1);
                    } else {
                        serverPlayer.sendSystemMessage(Component.literal(
                                "The Puppeteer cannot be summoned while another boss encounter is active.")
                                .withStyle(ChatFormatting.RED));
                    }
                }
                return InteractionResult.SUCCESS;
            }
        };
        return Registry.register(BuiltInRegistries.ITEM, key, item);
    }

    private static final double BASE_LOGICAL_HEALTH = 20_000_000.0D;
    private static final double ENTITY_HEALTH = 1024.0D;
    private static final int HALF_ARENA = 18;
    private static final int ARENA_HEIGHT = 20;
    private static final ServerBossEvent BAR = new ServerBossEvent(UUID.randomUUID(),
            Component.literal("Puppeteer"), BossEvent.BossBarColor.PURPLE, BossEvent.BossBarOverlay.PROGRESS);

    private static PuppetEntity puppet;
    private static ServerLevel level;
    private static BlockPos center;
    private static double logicalMaxHealth;
    private static float lastHealth;
    private static int attackCooldown;
    private static int attackTicks;
    private static int attackType;
    private static int slamWaveTicks;
    private static double slamWaveRadius;
    private static double laserAngle;
    private static Display.BlockDisplay laserDisplay;
    private static PuppetEntity snatchHandEntity;
    private static final Set<UUID> PARTICIPANTS = new LinkedHashSet<>();
    private static final Set<UUID> BANISHED = new HashSet<>();
    // A player can only be hit once by each individual shockwave, even while the ring overlaps their hitbox for several ticks.
    private static final Set<UUID> SLAM_HIT_PLAYERS = new HashSet<>();
    private static final Map<UUID, ReturnPoint> RETURN_POINTS = new HashMap<>();
    private static final List<TntMark> TNT_MARKS = new ArrayList<>();
    private static final Map<UUID, Double> PLAYER_DAMAGE = new HashMap<>();

    private PuppetEncounter() {}

    public static void initialize() {
        ServerLivingEntityEvents.AFTER_DAMAGE.register((entity, source, baseDamage, damageTaken, blocked) -> {
            if (puppet == null || entity != puppet || damageTaken <= 0.0F) return;
            puppet.setPuppetAnimation(2);
            if (source.getEntity() instanceof ServerPlayer player) {
                PARTICIPANTS.add(player.getUUID());
                PLAYER_DAMAGE.merge(player.getUUID(), (double) damageTaken, Double::sum);
            }
        });
        ServerLivingEntityEvents.AFTER_DEATH.register((entity, source) -> {
            if (puppet != null && entity == puppet) finish(true);
        });
        ServerTickEvents.END_SERVER_TICK.register(PuppetEncounter::tick);
    }

    public static boolean isActive() { return puppet != null && puppet.isAlive(); }

    public static boolean summonForTesting(ServerPlayer caller) {
        if (isActive() || MaxorEncounter.isActive() || StormEncounter.isActive()
                || GoldorEncounter.isActive() || NecronEncounter.isActive()) return false;
        level = (ServerLevel) caller.level();
        center = caller.blockPosition().below().immutable();
        if (!PuppetArena.build(level, center)) { clear(); return false; }

        PARTICIPANTS.clear();
        BANISHED.clear();
        SLAM_HIT_PLAYERS.clear();
        RETURN_POINTS.clear();
        PLAYER_DAMAGE.clear();
        for (ServerPlayer player : level.getServer().getPlayerList().getPlayers()) {
            if (player.level() == level && player.distanceToSqr(caller) <= 48.0D * 48.0D) {
                PARTICIPANTS.add(player.getUUID());
            }
        }
        if (PARTICIPANTS.isEmpty()) PARTICIPANTS.add(caller.getUUID());

        int partySize = PARTICIPANTS.size();
        logicalMaxHealth = Math.ceil(BASE_LOGICAL_HEALTH * Math.pow(1.5D, partySize - 1));
        PuppetEntity created = PuppetEntities.PUPPET.create(level, EntitySpawnReason.MOB_SUMMONED);
        if (created == null) { PuppetArena.restore(); clear(); return false; }
        created.setPos(center.getX() + 0.5D, center.getY() + 1.0D, center.getZ() + 0.5D);
        created.setCustomName(Component.literal("THE PUPPETEER").withStyle(s -> s.withColor(0xAA55FF).withBold(true)));
        created.setCustomNameVisible(true);
        created.setNoAi(true);
        created.setNoGravity(true);
        created.getAttribute(Attributes.MAX_HEALTH).setBaseValue(ENTITY_HEALTH);
        created.setHealth((float) ENTITY_HEALTH);
        if (!level.addFreshEntity(created)) { PuppetArena.restore(); clear(); return false; }

        puppet = created;
        lastHealth = (float) ENTITY_HEALTH;
        attackCooldown = 100;
        attackTicks = 0;
        slamWaveTicks = 0;
        laserAngle = 0.0D;
        BAR.removeAllPlayers();
        BAR.setProgress(1.0F);
        BAR.setName(Component.literal("Puppeteer: " + String.format(Locale.ROOT, "%,.0f", logicalMaxHealth)
                + " / " + String.format(Locale.ROOT, "%,.0f", logicalMaxHealth) + " HP"));
        for (ServerPlayer player : level.getServer().getPlayerList().getPlayers())
            if (PARTICIPANTS.contains(player.getUUID())) BAR.addPlayer(player);
        caller.sendSystemMessage(Component.literal("THE PUPPET HAS AWAKENED!")
                .withStyle(s -> s.withColor(0xAA55FF).withBold(true)));
        caller.sendSystemMessage(Component.literal("Party size: " + partySize + " | Health: "
                + String.format(Locale.ROOT, "%,.0f", logicalMaxHealth) + " HP")
                .withStyle(ChatFormatting.LIGHT_PURPLE));
        level.playSound(null, center, SoundEvents.ENDERMAN_SCREAM, SoundSource.HOSTILE, 3.0F, 0.65F);
        return true;
    }

    private static void tick(MinecraftServer server) {
        if (puppet == null || level == null) return;
        if (!puppet.isAlive() || puppet.isRemoved()) { finish(false); return; }

        float current = puppet.getHealth();
        if (current > lastHealth) puppet.setHealth(lastHealth);
        else lastHealth = current;

        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            if (player.level() == level && PARTICIPANTS.contains(player.getUUID())
                    && player.distanceToSqr(puppet) < 64.0D * 64.0D) BAR.addPlayer(player);
            else BAR.removePlayer(player);
        }

        tickTntMarks();
        if (puppet != null && puppet.getPuppetAnimation() == 2
                && puppet.getPuppetAnimationTime(0.0F) > 0.65F) {
            puppet.setPuppetAnimation(attackType == 1 && attackTicks <= 45 ? 1 : 0);
        }
        if (attackTicks > 0) {
            tickAttack();
        } else if (--attackCooldown <= 0) {
            beginAttack(level.getRandom().nextInt(4));
        }

        if (puppet == null) return;
        float progress = Math.max(0.0F, Math.min(1.0F, puppet.getHealth() / (float) ENTITY_HEALTH));
        BAR.setProgress(progress);
        double shown = logicalMaxHealth * progress;
        BAR.setName(Component.literal("Puppeteer: " + String.format(Locale.ROOT, "%,.0f", shown)
                + " / " + String.format(Locale.ROOT, "%,.0f", logicalMaxHealth) + " HP"));
    }

    private static void beginAttack(int attack) {
        attackType = attack;
        attackTicks = 0;
        attackCooldown = 180 + level.getRandom().nextInt(101);
        switch (attack) {
            case 0 -> {
                // 40-tick warning, followed by the 23-tick snatch animation.
                attackTicks = 63;
                warnPlayers("YOINK! THE PUPPET IS ABOUT TO SNATCH SOMEONE!");
            }
            case 1 -> {
                attackTicks = 70;
                slamWaveTicks = 0;
                SLAM_HIT_PLAYERS.clear();
                slamWaveRadius = 0.0D;
                puppet.setPuppetAnimation(0);
                puppet.setDeltaMovement(0.0D, 0.35D, 0.0D);
                broadcast("JUMP! THE PUPPET IS SLAMMING THE GROUND!");
            }
            case 2 -> {
                attackTicks = 100;
                laserAngle = 0.0D;
                laserDisplay = createDisplay(block("light_blue_stained_glass"),
                        new Vec3(center.getX() + 0.5D, center.getY() + 1.0D, center.getZ() + 0.5D),
                        new Vector3f(0.45F, 0.45F, 36.0F), new Quaternionf());
                broadcast("A BEAM OF LIGHT IS SWEEPING THE ARENA!");
            }
            default -> {
                // Give players two full seconds to react before the TNT carpet begins.
                attackTicks = 160;
                puppet.setNoGravity(true);
                warnPlayers("BOMBS AWAY! THE PUPPET IS PREPARING A TNT CARPET!");
            }
        }
    }

    private static net.minecraft.world.level.block.Block block(String path) {
        return net.minecraft.core.registries.BuiltInRegistries.BLOCK.getValue(
                net.minecraft.resources.Identifier.withDefaultNamespace(path));
    }

    private static Display.BlockDisplay createDisplay(net.minecraft.world.level.block.Block block, Vec3 pos,
                                                        Vector3f scale, Quaternionf rotation) {
        Display.BlockDisplay display = EntityTypes.BLOCK_DISPLAY.create(level, EntitySpawnReason.COMMAND);
        if (display == null) return null;
        display.setBlockState(block.defaultBlockState());
        display.setTransformation(new Transformation(new Vector3f(), rotation, scale, new Quaternionf()));
        display.setNoGravity(true);
        display.setInvulnerable(true);
        display.setPos(pos.x, pos.y, pos.z);
        return level.addFreshEntity(display) ? display : null;
    }

    private static void tickAttack() {
        attackTicks--;
        switch (attackType) {
            case 0 -> tickSnatch();
            case 1 -> tickSlam();
            case 2 -> tickLaser();
            case 3 -> tickTntCarpet();
        }
    }

    /** The hand sweeps through a real dodgeable grab area; only players it touches are snatched. */
    private static void tickSnatch() {
        // The opening 40 ticks are a warning window; the hand moves only afterward.
        if (attackTicks > 23) return;

        double t = 1.0D - attackTicks / 23.0D;
        double handX = puppet.getX() + Math.sin(t * Math.PI) * 2.0D;
        // Keep the hand anchored at the arena floor; its Blockbench animation supplies the reach and finger curl.
        double handY = center.getY() + 1.0D;
        double handZ = puppet.getZ() + Math.cos(t * Math.PI) * 2.0D;
        if (snatchHandEntity == null || snatchHandEntity.isRemoved()) {
            snatchHandEntity = PuppetEntities.PUPPET_HAND.create(level, EntitySpawnReason.COMMAND);
            if (snatchHandEntity != null) {
                snatchHandEntity.setNoAi(true);
                snatchHandEntity.setNoGravity(true);
                snatchHandEntity.setInvulnerable(true);
                snatchHandEntity.setPos(handX, handY, handZ);
                if (!level.addFreshEntity(snatchHandEntity)) snatchHandEntity = null;
            }
        }
        if (snatchHandEntity != null) snatchHandEntity.setPos(handX, handY, handZ);

        // Check the moving hand every tick, rather than automatically choosing the nearest player.
        // Moving clear of this small area avoids the grab entirely.
        for (ServerPlayer player : level.getEntitiesOfClass(ServerPlayer.class,
                new net.minecraft.world.phys.AABB(handX - 1.35D, handY - 0.25D, handZ - 1.35D,
                        handX + 1.35D, handY + 2.0D, handZ + 1.35D))) {
            if (player.level() != level || !player.isAlive()
                    || !PARTICIPANTS.contains(player.getUUID())
                    || BANISHED.contains(player.getUUID())) continue;
            if (Math.abs(player.getX() - handX) > 1.35D
                    || Math.abs(player.getZ() - handZ) > 1.35D
                    || player.getBoundingBox().maxY < handY - 0.25D
                    || player.getBoundingBox().minY > handY + 2.0D) continue;

            if (snatchHandEntity != null) snatchHandEntity.discard();
            snatchHandEntity = null;
            banish(player);
            return;
        }

        if (attackTicks == 0) {
            if (snatchHandEntity != null) snatchHandEntity.discard();
            snatchHandEntity = null;
            // Nobody was inside the hand's grab area: the attack was successfully dodged.
        }
    }

    private static void banish(ServerPlayer player) {
        List<ServerLevel> destinations = new ArrayList<>();
        for (ResourceKey<Level> key : List.of(Level.OVERWORLD, Level.NETHER, Level.END)) {
            if (player.level().dimension() == key) continue;
            ServerLevel destination = level.getServer().getLevel(key);
            if (destination != null) destinations.add(destination);
        }
        if (destinations.isEmpty()) return;
        ServerLevel destination = destinations.get(level.getRandom().nextInt(destinations.size()));
        RETURN_POINTS.put(player.getUUID(), new ReturnPoint(level, player.getX(), player.getY(), player.getZ(),
                player.getYRot(), player.getXRot()));
        BANISHED.add(player.getUUID());
        BAR.removePlayer(player);
        double x = 0.5D;
        double z = 0.5D;
        double y = destination.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING, 0, 0) + 1.0D;
        player.teleportTo(destination, x, y, z, Set.of(), player.getYRot(), player.getXRot(), false);
        player.sendSystemMessage(Component.literal("THE PUPPET HAS SNATCHED YOU. You are banished until it dies; you will receive no reward.")
                .withStyle(s -> s.withColor(0xAA55FF).withBold(true)));
    }

    /** A rising ring travels across the floor; jumping over it avoids the permanent stack. */
    private static void tickSlam() {
        if (attackTicks == 45) {
            puppet.setPuppetAnimation(1);
            puppet.setDeltaMovement(0.0D, -0.8D, 0.0D);
            level.playSound(null, puppet.blockPosition(), SoundEvents.GENERIC_EXPLODE.value(),
                    SoundSource.HOSTILE, 3.0F, 0.65F);
            level.sendParticles(net.minecraft.core.particles.ParticleTypes.EXPLOSION,
                    puppet.getX(), center.getY() + 1.0D, puppet.getZ(), 8, 0.5D, 0.1D, 0.5D, 0.0D);
        }
        if (attackTicks == 31) puppet.setPuppetAnimation(0);
        if (attackTicks <= 45) {
            slamWaveTicks++;
            slamWaveRadius = Math.min(HALF_ARENA - 0.5D, slamWaveTicks * 0.55D);
            if (slamWaveTicks % 4 == 0) {
                for (int i = 0; i < 32; i++) {
                    double a = Math.PI * 2.0D * i / 32.0D;
                    level.sendParticles(net.minecraft.core.particles.ParticleTypes.SONIC_BOOM,
                            puppet.getX() + Math.cos(a) * slamWaveRadius, center.getY() + 0.12D,
                            puppet.getZ() + Math.sin(a) * slamWaveRadius, 1, 0, 0, 0, 0);
                }
            }
            for (ServerPlayer player : level.getEntitiesOfClass(ServerPlayer.class,
                    new net.minecraft.world.phys.AABB(center).inflate(24.0D))) {
                if (player.level() != level || !PARTICIPANTS.contains(player.getUUID())
                        || BANISHED.contains(player.getUUID()) || !player.isAlive()) continue;
                double distance = Math.hypot(player.getX() - (center.getX() + 0.5D),
                        player.getZ() - (center.getZ() + 0.5D));
                // Compare the player's feet to the local floor, not to the boss center.
                int floorX = net.minecraft.util.Mth.floor(player.getX());
                int floorZ = net.minecraft.util.Mth.floor(player.getZ());
                double floorY = level.getHeight(
                        net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                        floorX, floorZ);
                double playerFeet = player.getBoundingBox().minY;
                if (playerFeet > floorY + 0.85D) continue;
                // Include the player's horizontal width so collision matches the visible ring.
                if (Math.abs(distance - slamWaveRadius) > 0.85D) continue;
                if (!SLAM_HIT_PLAYERS.add(player.getUUID())) continue;
                SkyblockPlayerState state = SkyblockPlayerState.get(player);
                state.addPuppetSlamStack();
                player.sendSystemMessage(Component.literal("The shockwave halved your maximum Health!")
                        .withStyle(ChatFormatting.RED));
            }
        }
    }

    /** Sweeping glass beam; each tick of contact deals 1% of custom maximum Health. */
    private static void tickLaser() {
        laserAngle += Math.PI / 50.0D;
        double dx = Math.cos(laserAngle) * 17.0D;
        double dz = Math.sin(laserAngle) * 17.0D;
        Vec3 start = new Vec3(center.getX() + 0.5D - dx, center.getY() + 1.0D,
                center.getZ() + 0.5D - dz);
        Vec3 end = new Vec3(center.getX() + 0.5D + dx, center.getY() + 1.0D,
                center.getZ() + 0.5D + dz);
        if (laserDisplay != null && laserDisplay.isAlive()) {
            laserDisplay.setPos(start.x, start.y, start.z);
            laserDisplay.setTransformation(new Transformation(new Vector3f(), new Quaternionf()
                    .rotationY((float) -laserAngle), new Vector3f(0.45F, 0.45F, 36.0F), new Quaternionf()));
        }
        for (ServerPlayer player : level.getEntitiesOfClass(ServerPlayer.class,
                new net.minecraft.world.phys.AABB(center).inflate(24.0D))) {
            if (player.level() != level || !player.isAlive() || BANISHED.contains(player.getUUID())) continue;
            Vec3 point = player.position().add(0.0D, 0.9D, 0.0D);
            Vec3 segment = end.subtract(start);
            double along = Math.max(0.0D, Math.min(1.0D, point.subtract(start).dot(segment) / segment.lengthSqr()));
            Vec3 closest = start.add(segment.scale(along));
            if (point.distanceTo(closest) <= 0.85D) {
                SkyblockPlayerState state = SkyblockPlayerState.get(player);
                float damage = Math.max(1.0F, state.maximumHealth() * 0.01F);
                boolean dead = state.applyTrueDamage(damage);
                DamageNumberHandler.show(level, player, damage, false);
                state.markCombat();
                if (dead) killPlayer(player);
            }
        }
    }

    /** The boss rises and circles the arena, laying harmless-to-terrain TNT markers. */
    private static void tickTntCarpet() {
        // No TNT markers are created during the 40-tick warning window.
        if (attackTicks > 120) return;
        int elapsed = 120 - attackTicks;
        double angle = -elapsed * (Math.PI * 2.0D / 120.0D);
        double radius = 13.0D;
        double x = center.getX() + 0.5D + Math.cos(angle) * radius;
        double z = center.getZ() + 0.5D + Math.sin(angle) * radius;
        puppet.setPos(x, center.getY() + 10.0D, z);
        if (elapsed % 7 == 0) {
            // The danger zone is exactly 7x7 blocks, matching the 3.5-block damage radius.
            // A bright floor overlay makes the landing area readable against the arena carpet.
            Display.BlockDisplay dangerZone = createDisplay(block("red_stained_glass"),
                    new Vec3(x - 3.5D, center.getY() + 0.025D, z - 3.5D),
                    new Vector3f(7.0F, 0.10F, 7.0F), new Quaternionf());
            Display.BlockDisplay tnt = createDisplay(Blocks.TNT,
                    new Vec3(x - 0.75D, center.getY() + 0.13D, z - 0.75D),
                    new Vector3f(1.5F, 1.5F, 1.5F), new Quaternionf());
            if (dangerZone != null || tnt != null) TNT_MARKS.add(new TntMark(tnt, dangerZone, x, z, 35));
        }
        if (attackTicks <= 1) {
            puppet.setPos(center.getX() + 0.5D, center.getY() + 1.0D, center.getZ() + 0.5D);
        }

    }

    private static void tickTntMarks() {
        Iterator<TntMark> iterator = TNT_MARKS.iterator();
        while (iterator.hasNext()) {
            TntMark mark = iterator.next();
            if (--mark.fuse <= 0 || (mark.tntDisplay != null && mark.tntDisplay.isRemoved())) {
                if (mark.tntDisplay != null) mark.tntDisplay.discard();
                if (mark.dangerZone != null) mark.dangerZone.discard();
                level.sendParticles(net.minecraft.core.particles.ParticleTypes.EXPLOSION,
                        mark.x, center.getY() + 0.4D, mark.z, 2, 0.4D, 0.2D, 0.4D, 0.0D);
                for (ServerPlayer player : level.getEntitiesOfClass(ServerPlayer.class,
                        new net.minecraft.world.phys.AABB(mark.x - 3.5D, center.getY(), mark.z - 3.5D,
                                mark.x + 3.5D, center.getY() + 5.0D, mark.z + 3.5D))) {
                    if (player.level() != level || !player.isAlive() || BANISHED.contains(player.getUUID())
                            || player.distanceToSqr(mark.x, player.getY(), mark.z) > 3.5D * 3.5D) continue;
                    SkyblockPlayerState state = SkyblockPlayerState.get(player);
                    float damage = Math.max(1.0F, state.maximumHealth() * 0.10F);
                    boolean dead = state.applyTrueDamage(damage);
                    DamageNumberHandler.show(level, player, damage, false);
                    state.markCombat();
                    if (dead) killPlayer(player);
                }
                iterator.remove();
            }
        }
    }

    private static ServerPlayer nearestPlayer() {
        ServerPlayer nearest = null;
        double best = 20.0D * 20.0D;
        for (ServerPlayer player : level.getServer().getPlayerList().getPlayers()) {
            if (player.level() != level || !player.isAlive() || BANISHED.contains(player.getUUID())
                    || !PARTICIPANTS.contains(player.getUUID())) continue;
            double distance = player.distanceToSqr(puppet);
            if (distance < best) { best = distance; nearest = player; }
        }
        return nearest;
    }

    private static void killPlayer(ServerPlayer player) {
        player.setHealth(0.0F);
        player.die(level.damageSources().generic());
    }

    private static void broadcast(String message) {
        for (UUID id : PARTICIPANTS) {
            ServerPlayer player = level.getServer().getPlayerList().getPlayer(id);
            if (player != null && !BANISHED.contains(id))
                player.sendSystemMessage(Component.literal(message).withStyle(ChatFormatting.LIGHT_PURPLE));
        }
    }

    /** Chat warning shown only to active participants, leaving the actionbar HUD untouched. */
    private static void warnPlayers(String message) {
        Component warning = Component.literal(message)
                .withStyle(style -> style.withColor(ChatFormatting.GOLD).withBold(true));
        for (UUID id : PARTICIPANTS) {
            ServerPlayer player = level.getServer().getPlayerList().getPlayer(id);
            if (player != null && !BANISHED.contains(id)) {
                player.sendSystemMessage(warning);
            }
        }
    }

    private static void finish(boolean killed) {
        if (level == null) return;
        MinecraftServer server = level.getServer();
        if (laserDisplay != null) laserDisplay.discard();
        if (snatchHandEntity != null) snatchHandEntity.discard();
        for (TntMark mark : TNT_MARKS) {
            if (mark.tntDisplay != null) mark.tntDisplay.discard();
            if (mark.dangerZone != null) mark.dangerZone.discard();
        }
        TNT_MARKS.clear();
        BAR.removeAllPlayers();

        // Return every snatched player only when the Puppet encounter ends.
        for (Map.Entry<UUID, ReturnPoint> entry : RETURN_POINTS.entrySet()) {
            ServerPlayer player = server.getPlayerList().getPlayer(entry.getKey());
            ReturnPoint point = entry.getValue();
            ServerLevel destination = server.getLevel(point.level.dimension());
            if (player != null && destination != null) {
                player.teleportTo(destination, point.x, point.y, point.z, Set.of(), point.yaw, point.pitch, false);
                player.sendSystemMessage(Component.literal("The Puppeteer's grip has released you.")
                        .withStyle(ChatFormatting.LIGHT_PURPLE));
            }
        }
        if (killed) {
            int rewarded = 0;
            for (UUID id : PARTICIPANTS) {
                if (BANISHED.contains(id)) continue;
                ServerPlayer player = server.getPlayerList().getPlayer(id);
                if (player == null) continue;
                SkyblockPlayerState.get(player).addLevelExperience(player, 1000);
                player.sendSystemMessage(Component.literal("The Puppet has been defeated! +1,000 Player XP")
                        .withStyle(ChatFormatting.GREEN));
                rewarded++;
            }
            server.getPlayerList().broadcastSystemMessage(Component.literal(
                    "The Puppet has been defeated! " + rewarded + " player(s) received rewards."), false);
        } else {
            server.getPlayerList().broadcastSystemMessage(Component.literal(
                    "The Puppet encounter has ended."), false);
        }
        if (puppet != null && puppet.isAlive()) puppet.discard();
        for (UUID id : PARTICIPANTS) {
            ServerPlayer player = server.getPlayerList().getPlayer(id);
            if (player != null) SkyblockPlayerState.get(player).clearPuppetSlamStacks();
        }
        PuppetArena.restore();
        SLAM_HIT_PLAYERS.clear();
        clear();
    }

    private static void clear() {
        puppet = null;
        level = null;
        center = null;
        logicalMaxHealth = 0.0D;
        lastHealth = 0.0F;
        attackTicks = 0;
        slamWaveTicks = 0;
        laserDisplay = null;
        snatchHandEntity = null;
        PARTICIPANTS.clear();
        BANISHED.clear();
        RETURN_POINTS.clear();
        PLAYER_DAMAGE.clear();
        TNT_MARKS.clear();
    }

    private record ReturnPoint(ServerLevel level, double x, double y, double z, float yaw, float pitch) {}
    private static final class TntMark {
        final Display.BlockDisplay tntDisplay;
        final Display.BlockDisplay dangerZone;
        final double x, z;
        int fuse;
        TntMark(Display.BlockDisplay tntDisplay, Display.BlockDisplay dangerZone, double x, double z, int fuse) {
            this.tntDisplay = tntDisplay;
            this.dangerZone = dangerZone;
            this.x = x;
            this.z = z;
            this.fuse = fuse;
        }
    }
}
