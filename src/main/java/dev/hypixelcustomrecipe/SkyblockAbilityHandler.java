package dev.hypixelcustomrecipe;

import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.projectile.hurtingprojectile.WitherSkull;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Java-driven item abilities migrated from the datapack. Each ability has its
 * own cooldown and spends from the player's shared mana pool.
 */
public final class SkyblockAbilityHandler {
    private static final Map<UUID, BreathState> ACTIVE_BREATHS = new ConcurrentHashMap<>();
    private static final Map<UUID, SlashState> ACTIVE_SLASHES = new ConcurrentHashMap<>();
    private static final Map<UUID, ScytheAttackState> ACTIVE_SCYTHE_ATTACKS = new ConcurrentHashMap<>();
    private static final Map<UUID, HealingRingState> ACTIVE_HEALING_RINGS = new ConcurrentHashMap<>();
    private static final Map<UUID, Integer> NECRON_SCYTHE_USES = new ConcurrentHashMap<>();
    private static final Map<UUID, UUID> NECRON_SCYTHE_SKULL_TARGETS = new ConcurrentHashMap<>();

    private SkyblockAbilityHandler() {
    }

    public static void initialize() {
        net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry.serverboundPlay()
                .register(DashRequestPayload.TYPE, DashRequestPayload.CODEC);
        net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry.serverboundPlay()
                .register(ScytheUsePayload.TYPE, ScytheUsePayload.CODEC);
        net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking.registerGlobalReceiver(
                DashRequestPayload.TYPE, (payload, context) -> {
                    if (payload.request()) context.server().execute(() ->
                            tryDashWithEmptyHand(context.player()));
                });
        net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking.registerGlobalReceiver(
                ScytheUsePayload.TYPE, (payload, context) -> {
                    if (payload.request()) context.server().execute(() -> {
                        ServerPlayer player = context.player();
                        if (player.getMainHandItem().is(DatapackItems.NECRONS_SCYTHE)) {
                            useNecronsScythe(player);
                        }
                    });
                });
        ServerLivingEntityEvents.ALLOW_DAMAGE.register((target, source, amount) -> {
            if (source.getDirectEntity() instanceof WitherSkull skull) {
                UUID expectedTarget = NECRON_SCYTHE_SKULL_TARGETS.remove(skull.getUUID());
                if (expectedTarget != null) {
                    if (target.getUUID().equals(expectedTarget)
                            && target.level() instanceof ServerLevel level) {
                        applyScytheTrueDamage(level, target, source, necronScytheDamage(target));
                    }
                    return false;
                }
            }
            return true;
        });
        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) -> {
            dispatcher.register(Commands.literal("accessorybag").executes(context -> {
                AccessoryBag.open(context.getSource().getPlayerOrException());
                return 1;
            }));
            dispatcher.register(Commands.literal("statviewer")
                    .then(Commands.literal("menu").executes(context -> {
                        showStatViewerMenu(context.getSource().getPlayerOrException());
                        return 1;
                    }))
                    .then(Commands.literal("stats").executes(context -> {
                        showStats(context.getSource().getPlayerOrException());
                        return 1;
                    }))
                    .then(Commands.literal("accessories").executes(context -> {
                        AccessoryBag.open(context.getSource().getPlayerOrException());
                        return 1;
                    }))
                    .then(Commands.literal("levels").executes(context -> {
                        showLevels(context.getSource().getPlayerOrException());
                        return 1;
                    }))
                    .then(Commands.literal("togglekeepinventory").executes(context -> {
                        ServerPlayer player = context.getSource().getPlayerOrException();
                        SkyblockPlayerState state = SkyblockPlayerState.get(player);
                        state.toggleKeepInventory();
                        player.sendSystemMessage(Component.literal("Keep Inventory: "
                                + (state.keepInventoryEnabled() ? "ON (-5% all stats)" : "OFF"))
                                .withStyle(style -> style.withColor(0x55FFFF)));
                        showStatViewerMenu(player);
                        return 1;
                    }))
                    .then(Commands.literal("toggleautopickup").executes(context -> {
                        ServerPlayer player = context.getSource().getPlayerOrException();
                        SkyblockPlayerState state = SkyblockPlayerState.get(player);
                        state.toggleAutoPickup();
                        player.sendSystemMessage(Component.literal("Automatic loot pickup: "
                                + (state.autoPickupEnabled() ? "ON" : "OFF"))
                                .withStyle(style -> style.withColor(0x55FFFF)));
                        showStatViewerMenu(player);
                        return 1;
                    }))
                    .then(Commands.literal("togglelevelmessages").executes(context -> {
                        ServerPlayer player = context.getSource().getPlayerOrException();
                        SkyblockPlayerState state = SkyblockPlayerState.get(player);
                        state.toggleLevelMessages();
                        player.sendSystemMessage(Component.literal("Level-up messages: "
                                + (state.levelMessagesEnabled() ? "ON" : "OFF"))
                                .withStyle(style -> style.withColor(0x55FFFF)));
                        showStatViewerMenu(player);
                        return 1;
                    })));
        });
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            for (ServerPlayer player : server.getPlayerList().getPlayers()) {
                BreathState breath = ACTIVE_BREATHS.get(player.getUUID());
                if (breath != null) tickDragonBreath(player, breath);
                SlashState slash = ACTIVE_SLASHES.get(player.getUUID());
                if (slash != null) tickScytheSlash(player, slash);
                ScytheAttackState scytheAttack = ACTIVE_SCYTHE_ATTACKS.get(player.getUUID());
                if (scytheAttack != null) tickNecronScytheAttack(player, scytheAttack);
                HealingRingState healingRing = ACTIVE_HEALING_RINGS.get(player.getUUID());
                if (healingRing != null) tickHealingRing(player, healingRing);
                OreTrackerSearch.tick(player);
            }
            ACTIVE_BREATHS.keySet().removeIf(id -> server.getPlayerList().getPlayer(id) == null);
            ACTIVE_SLASHES.keySet().removeIf(id -> server.getPlayerList().getPlayer(id) == null);
            ACTIVE_SCYTHE_ATTACKS.keySet().removeIf(id -> server.getPlayerList().getPlayer(id) == null);
        });
        ServerLifecycleEvents.SERVER_STOPPING.register(server -> {
            ACTIVE_BREATHS.clear();
            ACTIVE_SLASHES.clear();
            ACTIVE_SCYTHE_ATTACKS.clear();
            ACTIVE_HEALING_RINGS.clear();
            OreTrackerSearch.clear();
        });

        UseItemCallback.EVENT.register((player, world, hand) -> {
            ItemStack stack = player.getItemInHand(hand);
            if (world.isClientSide() || !(player instanceof ServerPlayer serverPlayer)) {
                return InteractionResult.PASS;
            }

            if (stack.isEmpty()) {
                return InteractionResult.PASS;
            } else if (stack.is(ModItems.AOTE)) {
                useAote(serverPlayer);
            } else if (stack.is(DatapackItems.AOTV)) {
                useAotv(serverPlayer);
            } else if (stack.is(DatapackItems.HYPERION)) {
                useHyperion(serverPlayer);
            } else if (stack.is(DatapackItems.ASTRAEA)) {
                useAstraea(serverPlayer);
            } else if (stack.is(DatapackItems.AOTD)) {
                useAotd(serverPlayer);
            } else if (stack.is(DatapackItems.NECRONS_SCYTHE)) {
                // The initial click is handled by the normal item-use event;
                // the client packet repeats the strike while right-click stays held.
                useNecronsScythe(serverPlayer);
            } else if (stack.is(DatapackItems.SOUL_BLADE)) {
                useSoulBlade(serverPlayer);
            } else if (stack.is(DatapackItems.ZOMBIE_SWORD)) {
                useZombieSword(serverPlayer);
            } else if (stack.is(DatapackItems.ORNATE_ZOMBIE_SWORD)) {
                useOrnateZombieSword(serverPlayer);
            } else if (stack.is(DatapackItems.EMBELLISHED_ZOMBIE_SWORD)) {
                useEmbellishedZombieSword(serverPlayer);
            } else if (stack.is(DatapackItems.ORE_TRACKER) || stack.is(DatapackItems.ORE_TRACKER_2)
                    || stack.is(DatapackItems.ORE_TRACKER_3) || stack.is(DatapackItems.ORE_TRACKER_4)
                    || stack.is(DatapackItems.ORE_TRACKER_5)) {
                useOreTracker(serverPlayer, stack);
            } else if (stack.is(ModItems.MINING_SACK) || stack.is(ModItems.COMBAT_SACK) || stack.is(ModItems.FARMING_SACK)) {
                SackHandler.open(serverPlayer, stack);
            } else if (stack.is(ModItems.DEEP_POCKET)) {
                DeepPocketHandler.open(serverPlayer);
            } else if (stack.is(DatapackItems.PERSONAL_DELETOR_1) || stack.is(DatapackItems.PERSONAL_DELETOR_2)
                    || stack.is(DatapackItems.PERSONAL_DELETOR_3) || stack.is(DatapackItems.PERSONAL_DELETOR_4)
                    || stack.is(DatapackItems.PERSONAL_DELETOR_5)) {
                PersonalDeletorHandler.open(serverPlayer, stack);
            } else if (stack.is(DatapackItems.STAT_VIEWER)) {
                showStatViewerMenu(serverPlayer);
            } else if (stack.is(DatapackItems.PET_ENDERMAN)) {
                activatePet(serverPlayer, SkyblockPlayerState.Pet.ENDERMAN);
                if (!serverPlayer.getAbilities().instabuild) stack.shrink(1);
            } else if (stack.is(DatapackItems.PET_ENDER_DRAGON)) {
                activatePet(serverPlayer, SkyblockPlayerState.Pet.ENDER_DRAGON);
                if (!serverPlayer.getAbilities().instabuild) stack.shrink(1);
            } else if (stack.is(DatapackItems.PET_GOLDEN_DRAGON)) {
                activatePet(serverPlayer, SkyblockPlayerState.Pet.GOLDEN_DRAGON);
                if (!serverPlayer.getAbilities().instabuild) stack.shrink(1);
            } else if (stack.is(DatapackItems.PET_IRON_GOLEM)) {
                activatePet(serverPlayer, SkyblockPlayerState.Pet.IRON_GOLEM);
                if (!serverPlayer.getAbilities().instabuild) stack.shrink(1);
            } else if (stack.is(DatapackItems.MAXOR_PET)) {
                activatePet(serverPlayer, SkyblockPlayerState.Pet.MAXOR);
            } else if (stack.is(DatapackItems.STORM_PET)) {
                activatePet(serverPlayer, SkyblockPlayerState.Pet.STORM);
            } else if (stack.is(DatapackItems.GOLDOR_PET)) {
                activatePet(serverPlayer, SkyblockPlayerState.Pet.GOLDOR);
            } else if (stack.is(DatapackItems.NECRON_PET)) {
                activatePet(serverPlayer, SkyblockPlayerState.Pet.NECRON);
            } else if (stack.is(DatapackItems.PET_REMOVER)) {
                activatePet(serverPlayer, SkyblockPlayerState.Pet.NONE);
                serverPlayer.sendSystemMessage(Component.literal("Your pet has been removed. Your normal stats have been restored."));
                if (!serverPlayer.getAbilities().instabuild) stack.shrink(1);
            } else {
                return InteractionResult.PASS;
            }
            return InteractionResult.SUCCESS;
        });
    }

    private static SkyblockManaState mana(ServerPlayer player) {
        return SkyblockPlayerState.get(player).mana();
    }

    private static boolean beginAbility(ServerPlayer player, String id, int cost, int cooldown) {
        SkyblockManaState mana = mana(player);
        if (mana.isOnCooldown(id)) return false;
        int adjustedCost = AccessoryBag.adjustAbilityManaCost(player, cost);
        if (!mana.spend(adjustedCost)) {
            player.sendSystemMessage(Component.literal("Not enough mana! (" + adjustedCost + " required)"));
            return false;
        }
        mana.setRegenerationDelay(40);
        mana.startCooldown(id, cooldown);
        return true;
    }

    /** Handles an empty-hand right-click and selects the strongest available dash. */
    public static boolean tryDashWithEmptyHand(ServerPlayer player) {
        if (!player.getMainHandItem().isEmpty()) return false;

        int pieces = ModArmorItems.dashPieceCount(player);
        boolean hasTalisman = AccessoryBag.hasSpeedTalisman(player);
        if (pieces <= 0 && !hasTalisman) return false;

        int armorDistance = switch (pieces) {
            case 1 -> 3;
            case 2 -> 6;
            case 3 -> 9;
            case 4 -> 12;
            default -> 0;
        };
        int armorCostPercent = switch (pieces) {
            case 1 -> 1;
            case 2 -> 3;
            case 3 -> 5;
            case 4 -> 6;
            default -> 0;
        };

        // The talisman adds five blocks and four percentage points to the
        // equipped Dash Armor's cost. By itself it provides a 10-block dash
        // for 5% of maximum Mana.
        if (hasTalisman && pieces > 0) {
            useDash(player, "dash_armor", armorCostPercent + 4, armorDistance + 5);
        } else if (hasTalisman) {
            useDash(player, "speed_talisman", 5, 10);
        } else {
            useDash(player, "dash_armor", armorCostPercent, armorDistance);
        }
        return true;
    }

    private static void useDash(ServerPlayer player, String abilityId, int costPercent, int distance) {
        int cost = (int) Math.round(mana(player).maximumMana() * (costPercent / 100.0D));
        dash(player, abilityId, cost, distance);
    }

    private static void dash(ServerPlayer player, String abilityId, int cost, int distance) {
        SkyblockManaState mana = mana(player);
        if (mana.isOnCooldown(abilityId)) {
            player.sendSystemMessage(Component.literal("Dash is on cooldown!"));
            return;
        }
        int adjustedCost = AccessoryBag.adjustAbilityManaCost(player, cost);
        if (!mana.spend(adjustedCost)) {
            player.sendSystemMessage(Component.literal("Not enough mana! (" + adjustedCost + " required)"));
            return;
        }
        mana.setRegenerationDelay(40);
        mana.startCooldown(abilityId, 5);
        // Lunge-style dash: apply directional momentum rather than teleporting.
        // Air drag over several ticks carries the player approximately the requested
        // distance. This does not modify food level or exhaustion.
        Vec3 look = player.getLookAngle().normalize();
        double lungeSpeed = distance / 5.8D;
        player.setDeltaMovement(look.scale(lungeSpeed));
        player.connection.send(new net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket(player));
        player.fallDistance = 0.0F;
        playSound(player, net.minecraft.sounds.SoundEvents.SHULKER_TELEPORT, 0.9F, 1.35F);
    }

    private static void useAote(ServerPlayer player) {
        if (!beginAbility(player, "aote", 15, 2)) return;

        Vec3 destination = player.position().add(player.getLookAngle().scale(5.0));
        player.teleportTo(destination.x, destination.y, destination.z);

        // Clear motion after teleporting and synchronize the zero velocity to
        // the client so the old movement packet cannot carry the player onward.
        player.setDeltaMovement(Vec3.ZERO);
        player.connection.send(new net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket(player));
        player.fallDistance = 0.0F;
        playSound(player, net.minecraft.sounds.SoundEvents.SHULKER_TELEPORT, 1.0F, 1.0F);
    }


    /** Shared preview entry point so the HUD uses the exact ability raycast. */
    public static BlockPos findRaycastTargetForPreview(ServerPlayer player) {
        return findRaycastTarget(player);
    }

    /** Reproduces the datapack's 640-step, 0.1-block raycast. */
    private static BlockPos findRaycastTarget(ServerPlayer player) {
        ServerLevel level = (ServerLevel) player.level();
        Vec3 eye = player.getEyePosition();
        Vec3 direction = player.getLookAngle();
        for (int step = 0; step < 640; step++) {
            Vec3 sample = eye.add(direction.scale(step * 0.1));
            BlockPos pos = BlockPos.containing(sample);
            if (!isRaycastIgnored(level.getBlockState(pos))) return pos;
        }
        return null;
    }

    private static boolean isRaycastIgnored(net.minecraft.world.level.block.state.BlockState state) {
        return state.isAir()
                || state.is(BlockTags.REPLACEABLE)
                || state.getFluidState().is(FluidTags.WATER)
                || state.getFluidState().is(FluidTags.LAVA)
                || state.is(Blocks.BUBBLE_COLUMN)
                || state.is(Blocks.FIRE)
                || state.is(Blocks.SOUL_FIRE)
                || state.is(Blocks.LIGHT);
    }

    /** Aspect of the Void: raycast up to 64 blocks and land above the hit block. */
    private static void useAotv(ServerPlayer player) {
        // Resolve a destination before charging mana or starting the cooldown.
        BlockPos target = findRaycastTarget(player);
        if (target == null) {
            player.sendSystemMessage(Component.literal("No valid teleport destination found."));
            return;
        }
        if (!beginAbility(player, "aotv", 50, 3)) return;
        Vec3 destination = Vec3.atBottomCenterOf(target).add(0.0, 1.0, 0.0);
        player.teleportTo(destination.x, destination.y, destination.z);
        player.fallDistance = 0.0F;
        ServerLevel level = (ServerLevel) player.level();
        level.sendParticles(ParticleTypes.PORTAL, destination.x, destination.y + 1.0, destination.z,
                45, 0.45, 0.8, 0.45, 0.15);
        level.sendParticles(ParticleTypes.REVERSE_PORTAL, destination.x, destination.y + 1.0, destination.z,
                25, 0.3, 0.6, 0.3, 0.05);
        playSound(player, net.minecraft.sounds.SoundEvents.SHULKER_TELEPORT, 1.0F, 1.0F);
    }

    /** Hyperion: 60 ability damage to living non-player targets within five blocks. */
    private static void useHyperion(ServerPlayer player) {
        if (!beginAbility(player, "hyperion", 150, 20)) return;
        ServerLevel level = (ServerLevel) player.level();
        double baseDamage = 200.0;
        DamageSource source = level.damageSources().explosion(null, player);
        for (LivingEntity target : level.getEntitiesOfClass(LivingEntity.class,
                player.getBoundingBox().inflate(5.0), entity -> isValidCombatTarget(entity, player)
                        && entity.distanceToSqr(player) <= 25.0)) {
            target.hurtServer(level, source, (float) abilityDamage(player, target, baseDamage));
        }
        level.sendParticles(ParticleTypes.EXPLOSION, player.getX(), player.getY() + 1.0, player.getZ(),
                1, 0.0, 0.0, 0.0, 0.0);
        level.sendParticles(ParticleTypes.LARGE_SMOKE, player.getX(), player.getY() + 1.0, player.getZ(),
                30, 1.5, 0.6, 1.5, 0.05);
        playSound(player, net.minecraft.sounds.SoundEvents.GENERIC_EXPLODE.value(), 1.0F, 1.2F);
    }

    /** Astraea: +500 Defense for ten seconds. */
    private static void useAstraea(ServerPlayer player) {
        if (!beginAbility(player, "astraea", 40, 200)) return;
        SkyblockPlayerState.get(player).startAstraeaOrbs();
        playSound(player, net.minecraft.sounds.SoundEvents.WITHER_AMBIENT, 0.6F, 1.6F);
    }

    /** Starts the datapack's ten-tick, widening dragon-breath beam. */
    private static void useAotd(ServerPlayer player) {
        if (!beginAbility(player, "aotd", 80, 12)) return;
        Vec3 direction = player.getLookAngle().normalize();
        Vec3 origin = player.getEyePosition().add(direction.scale(0.3)).add(0.0, -0.1, 0.0);
        double baseDamage = 100.0;
        ACTIVE_BREATHS.put(player.getUUID(), new BreathState(origin, direction, baseDamage));
        playSound(player, net.minecraft.sounds.SoundEvents.ENDER_DRAGON_GROWL, 1.0F, 1.0F);
    }

    private static void tickDragonBreath(ServerPlayer player, BreathState breath) {
        ServerLevel level = (ServerLevel) player.level();
        int step = ++breath.step;
        double distance = step * 0.5;
        double radius = 0.2 + step * 0.125;
        Vec3 center = breath.origin.add(breath.direction.scale(distance));

        Vec3 right = breath.direction.cross(new Vec3(0.0, 1.0, 0.0));
        if (right.lengthSqr() < 1.0E-6) right = new Vec3(1.0, 0.0, 0.0);
        right = right.normalize();
        Vec3 up = right.cross(breath.direction).normalize();

        for (int i = 0; i < 24; i++) {
            double angle = (Math.PI * 2.0 * i) / 24.0;
            Vec3 point = center.add(right.scale(Math.cos(angle) * radius))
                    .add(up.scale(Math.sin(angle) * radius));
            level.sendParticles(ParticleTypes.FLAME, point.x, point.y, point.z,
                    1, 0.0, 0.0, 0.0, 0.0);
        }

        AABB area = new AABB(center, center).inflate(radius + 0.295);
        DamageSource source = level.damageSources().source(DamageTypes.MAGIC, null, player);
        for (LivingEntity target : level.getEntitiesOfClass(LivingEntity.class, area,
                entity -> isValidTarget(entity, player))) {
            if (breath.hitTargets.add(target.getUUID())) {
                target.hurtServer(level, source, (float) abilityDamage(player, target, breath.baseDamage));
            }
        }

        if (step >= 10) ACTIVE_BREATHS.remove(player.getUUID());
    }

    private static final class BreathState {
        private final Vec3 origin;
        private final Vec3 direction;
        private final double baseDamage;
        private final Set<UUID> hitTargets = new HashSet<>();
        private int step;

        private BreathState(Vec3 origin, Vec3 direction, double baseDamage) {
            this.origin = origin;
            this.direction = direction;
            this.baseDamage = baseDamage;
        }
    }

    /** Necron's Scythe: each activation deals damage once per tick for ten ticks. */
    private static void useNecronsScythe(ServerPlayer player) {
        // No cooldown: a new click immediately refreshes the active 10-tick sweep.
        // Repeated right-click packets while held keep the attack responsive without
        // charging mana again until the current sweep has finished.
        boolean attackAlreadyActive = ACTIVE_SCYTHE_ATTACKS.containsKey(player.getUUID());
        boolean freeNecronScythe =
                SkyblockPlayerState.get(player).activePet() == SkyblockPlayerState.Pet.NECRON;
        if (!attackAlreadyActive && !freeNecronScythe) {
            SkyblockManaState scytheMana = mana(player);
            int adjustedCost = AccessoryBag.adjustAbilityManaCost(player, 1);
            if (!scytheMana.spend(adjustedCost)) {
                player.sendSystemMessage(Component.literal("Not enough mana! (" + adjustedCost + " required)"));
                return;
            }
            scytheMana.setRegenerationDelay(40);
        }

        Vec3 direction = player.getLookAngle().normalize();
        ACTIVE_SCYTHE_ATTACKS.put(player.getUUID(),
                new ScytheAttackState(player.getEyePosition(), direction));
        Vec3 slashCenter = player.getEyePosition().add(direction.scale(3.0));
        Vec3 right = direction.cross(new Vec3(0.0, 1.0, 0.0));
        if (right.lengthSqr() < 1.0E-6) right = new Vec3(1.0, 0.0, 0.0);
        ACTIVE_SLASHES.put(player.getUUID(), new SlashState(slashCenter, right.normalize()));
        playSound(player, net.minecraft.sounds.SoundEvents.PLAYER_ATTACK_SWEEP, 1.0F, 0.8F);
    }

    private static void tickNecronScytheAttack(ServerPlayer player, ScytheAttackState attack) {
        ServerLevel level = (ServerLevel) player.level();
        Vec3 origin = attack.origin;
        Vec3 direction = attack.direction;
        Vec3 slashEnd = origin.add(direction.scale(3.0D));
        AABB corridor = new AABB(origin, slashEnd).inflate(1.5D);
        DamageSource source = level.damageSources().source(DamageTypes.DRAGON_BREATH, null, player);

        for (LivingEntity target : level.getEntitiesOfClass(LivingEntity.class, corridor,
                entity -> isValidScytheTarget(entity, player))) {
            Vec3 toTarget = target.position().subtract(origin);
            double along = Math.max(0.0D, Math.min(3.0D, toTarget.dot(direction)));
            Vec3 closestPoint = origin.add(direction.scale(along));
            if (!target.getBoundingBox().inflate(1.5D).contains(closestPoint)) continue;

            applyScytheTrueDamage(level, target, source, necronScytheDamage(target));
        }

        int uses = NECRON_SCYTHE_USES.merge(player.getUUID(), 1, Integer::sum);
        if (uses >= 50) {
            NECRON_SCYTHE_USES.put(player.getUUID(), 0);
            fireNecronScytheSpecial(player, level);
        }

        if (++attack.age >= 10) {
            ACTIVE_SCYTHE_ATTACKS.remove(player.getUUID());
        }
    }

    private static final class ScytheAttackState {
        private final Vec3 origin;
        private final Vec3 direction;
        private int age;

        private ScytheAttackState(Vec3 origin, Vec3 direction) {
            this.origin = origin;
            this.direction = direction;
        }
    }

    /** Soul Blade reuses Necron's Scythe's slash, target scan, cost, and cooldown. */
    private static void useSoulBlade(ServerPlayer player) {
        useScytheAbility(player, true);
    }

    private static void useScytheAbility(ServerPlayer player, boolean soulBlade) {
        String abilityId = soulBlade ? "soul_blade" : "necrons_scythe";
        boolean freeNecronScythe = !soulBlade
                && SkyblockPlayerState.get(player).activePet() == SkyblockPlayerState.Pet.NECRON;
        if (soulBlade) {
            if (!beginAbility(player, abilityId, 100, 1)) {
                if (mana(player).isOnCooldown(abilityId)) {
                    player.sendSystemMessage(Component.literal("Soul Blade is recharging!"));
                }
                return;
            }
        } else if (!freeNecronScythe) {
            // Necron's Scythe has no cooldown; it still spends its normal mana cost.
            SkyblockManaState scytheMana = mana(player);
            int adjustedCost = AccessoryBag.adjustAbilityManaCost(player, 1);
            if (!scytheMana.spend(adjustedCost)) {
                player.sendSystemMessage(Component.literal("Not enough mana! (" + adjustedCost + " required)"));
                return;
            }
            scytheMana.setRegenerationDelay(40);
        }
        ServerLevel level = (ServerLevel) player.level();
        Vec3 direction = player.getLookAngle().normalize();
        Vec3 origin = player.getEyePosition();
        Set<UUID> hitTargets = new HashSet<>();
        DamageSource source = level.damageSources().source(DamageTypes.DRAGON_BREATH, null, player);

        if (soulBlade) {
            // Soul Blade fires a narrow, visible ten-block beam in the exact
            // direction the player is looking.
            for (double distance = 0.15D; distance <= 10.0D; distance += 0.15D) {
                Vec3 point = origin.add(direction.scale(distance));
                level.sendParticles(ParticleTypes.END_ROD,
                        point.x, point.y, point.z, 1, 0.015D, 0.015D, 0.015D, 0.0D);
                level.sendParticles(ParticleTypes.SOUL_FIRE_FLAME,
                        point.x, point.y, point.z, 1, 0.025D, 0.025D, 0.025D, 0.0D);

                AABB area = new AABB(point, point).inflate(0.55D);
                for (LivingEntity target : level.getEntitiesOfClass(LivingEntity.class, area,
                        entity -> isValidScytheTarget(entity, player)
                                && entity.getBoundingBox().inflate(0.1D).contains(point))) {
                    if (hitTargets.add(target.getUUID())) {
                        double maximumHealth = target instanceof ServerPlayer targetPlayer
                                ? SkyblockPlayerState.get(targetPlayer).maximumHealth()
                                : StormEncounter.isStorm(target)
                                    ? StormEncounter.logicalMaximumHealth()
                                    : MaxorEncounter.isMaxor(target)
                                        ? MaxorEncounter.logicalMaximumHealth()
                                        : GoldorEncounter.isGoldor(target)
                                            ? GoldorEncounter.logicalMaximumHealth()
                                            : NecronEncounter.isNecron(target)
                                            ? NecronEncounter.logicalMaximumHealth()
                                            : target.getMaxHealth();
                        // During Necron, Soul Blade deals a flat 10% max-HP true-damage
                        // hit to the Voidridden wave. Their damage deliberately ignores
                        // the normal digit-based scaling used for other targets.
                        boolean necronVoidridden = NecronEncounter.isActive()
                                && (target instanceof dev.hypixelcustomrecipe.entity.voidridden.VoidriddenSkeleton
                                || target instanceof dev.hypixelcustomrecipe.entity.voidridden.VoidriddenSpider
                                || target instanceof dev.hypixelcustomrecipe.entity.voidridden.VoidriddenZombie
                                || target instanceof dev.hypixelcustomrecipe.entity.voidridden.VoidriddenEnderman);
                        boolean trialEnemy = WitherPetAbilities.isWitherTrialEnemy(target);
                        SkyblockPlayerState.Pet activePet = SkyblockPlayerState.get(player).activePet();
                        double percentage;
                        if (necronVoidridden) {
                            percentage = 0.10D;
                        } else {
                            int healthDigits = Math.max(3,
                                    Long.toString(Math.max(1L, (long) Math.ceil(maximumHealth))).length());
                            percentage = Math.max(0.0025D, 0.035D / healthDigits);
                        }
                        double petSoulBladeBonus = switch (activePet) {
                            case STORM -> trialEnemy ? 0.005D : 0.065D;
                            case NECRON -> trialEnemy ? 0.065D : 0.215D;
                            default -> 0.0D;
                        };
                        percentage += petSoulBladeBonus;
                        double soulBladeDamage = maximumHealth * percentage;
                        if (NecronEncounter.isNecron(target)) {
                            // Preserve the existing 250,000 logical base hit, then add the pet's
                            // percentage-point bonus against this Trial boss.
                            soulBladeDamage = NecronEncounter.toEntityDamage(
                                    250_000.0D + maximumHealth * petSoulBladeBonus);
                        } else if (StormEncounter.isStorm(target)) {
                            soulBladeDamage = StormEncounter.toEntityDamage(soulBladeDamage);
                        } else if (MaxorEncounter.isMaxor(target)) {
                            soulBladeDamage = MaxorEncounter.toEntityDamage(soulBladeDamage);
                        } else if (GoldorEncounter.isGoldor(target)) {
                            // Goldor is balanced around a maximum of 400,000 logical Soul Blade damage per hit.
                            soulBladeDamage = GoldorEncounter.toEntityDamage(
                                    Math.min(400_000.0D, soulBladeDamage));
                        }
                        applyScytheTrueDamage(level, target, source, (float) soulBladeDamage);
                    }
                }
            }
            playSound(player, net.minecraft.sounds.SoundEvents.PLAYER_ATTACK_SWEEP, 1.0F, 0.8F);
            return;
        }

        // Treat the whole three-block reach as one continuous swept volume.
        // The previous point-by-point scan tested entity positions against small
        // spheres, which could miss targets whose hitboxes crossed the slash path.
        Vec3 slashEnd = origin.add(direction.scale(3.0D));
        AABB corridor = new AABB(origin, slashEnd).inflate(1.5D);
        for (LivingEntity target : level.getEntitiesOfClass(LivingEntity.class, corridor,
                entity -> isValidScytheTarget(entity, player))) {
            // Find the closest point on the player-to-slash segment to the target's
            // position, then test that point against the target's expanded hitbox.
            Vec3 toTarget = target.position().subtract(origin);
            double along = Math.max(0.0D, Math.min(3.0D, toTarget.dot(direction)));
            Vec3 closestPoint = origin.add(direction.scale(along));
            if (!target.getBoundingBox().inflate(1.5D).contains(closestPoint)) {
                continue;
            }
            if (hitTargets.add(target.getUUID())) {
                // Necron's Scythe removes a percentage of current HP, with an
                // execution threshold based on the target's maximum HP.
                applyScytheTrueDamage(level, target, source, necronScytheDamage(target));
            }
        }

        int uses = NECRON_SCYTHE_USES.merge(player.getUUID(), 1, Integer::sum);
        if (uses >= 50) {
            NECRON_SCYTHE_USES.put(player.getUUID(), 0);
            fireNecronScytheSpecial(player, level);
        }

        Vec3 slashCenter = player.getEyePosition().add(direction.scale(3.0));
        Vec3 right = direction.cross(new Vec3(0.0, 1.0, 0.0));
        if (right.lengthSqr() < 1.0E-6) right = new Vec3(1.0, 0.0, 0.0);
        ACTIVE_SLASHES.put(player.getUUID(), new SlashState(slashCenter, right.normalize()));
        playSound(player, net.minecraft.sounds.SoundEvents.PLAYER_ATTACK_SWEEP, 1.0F, 0.8F);
    }

    /**
     * Removes (9 - the number of maximum-health digits)% of current health.
     * The result is clamped to 0.5%, and the hit always deals at least 1 logical HP.
     * Custom encounter bosses are measured in their displayed/logical HP scale.
     */
    public static float necronScytheDamage(LivingEntity target) {
        double maximumHealth = scytheMaximumHealth(target);
        double currentHealth = scytheCurrentHealth(target);
        if (maximumHealth <= 0.0D || currentHealth <= 0.0D) return 0.0F;
        int healthDigits = Long.toString(Math.max(1L, (long) Math.ceil(maximumHealth))).length();
        double percentage = Math.max(0.005D, (9.0D - healthDigits) / 100.0D);
        double logicalDamage = Math.max(1.0D, currentHealth * percentage);
        return (float) scytheToEntityDamage(target, logicalDamage);
    }

    private static double scytheCurrentHealth(LivingEntity target) {
        if (target instanceof ServerPlayer player) return SkyblockPlayerState.get(player).currentHealth();
        double backingHealth = target.getHealth();
        if (MaxorEncounter.isMaxor(target) || StormEncounter.isStorm(target)
                || GoldorEncounter.isGoldor(target) || NecronEncounter.isNecron(target)) {
            return backingHealth / Math.max(1.0D, target.getMaxHealth()) * scytheMaximumHealth(target);
        }
        return backingHealth;
    }

    private static double scytheToEntityDamage(LivingEntity target, double logicalDamage) {
        if (MaxorEncounter.isMaxor(target) || StormEncounter.isStorm(target)
                || GoldorEncounter.isGoldor(target) || NecronEncounter.isNecron(target)) {
            return logicalDamage * target.getMaxHealth() / Math.max(1.0D, scytheMaximumHealth(target));
        }
        return logicalDamage;
    }

    private static double scytheMaximumHealth(LivingEntity target) {
        return target instanceof ServerPlayer targetPlayer
                ? SkyblockPlayerState.get(targetPlayer).maximumHealth()
                : StormEncounter.isStorm(target)
                    ? StormEncounter.logicalMaximumHealth()
                    : MaxorEncounter.isMaxor(target)
                        ? MaxorEncounter.logicalMaximumHealth()
                        : GoldorEncounter.isGoldor(target)
                            ? GoldorEncounter.logicalMaximumHealth()
                            : NecronEncounter.isNecron(target)
                                ? NecronEncounter.logicalMaximumHealth()
                                : target.getMaxHealth();
    }

    /** Fires a Wither Skull toward the nearest living non-player target. */
    public static void fireNecronScytheSpecial(LivingEntity owner, ServerLevel level) {
        LivingEntity target = level.getEntitiesOfClass(LivingEntity.class,
                        owner.getBoundingBox().inflate(64.0D),
                        entity -> entity != owner && !(entity instanceof Player) && entity.isAlive())
                .stream()
                .min(java.util.Comparator.comparingDouble(owner::distanceToSqr))
                .orElse(null);
        if (target == null) return;

        WitherSkull skull = EntityTypes.WITHER_SKULL.create(level, EntitySpawnReason.TRIGGERED);
        if (skull == null) return;
        Vec3 aim = target.position().add(0.0D, target.getBbHeight() * 0.5D, 0.0D)
                .subtract(owner.getEyePosition()).normalize();
        skull.setOwner(owner);
        skull.setPos(owner.getEyePosition());
        skull.setDeltaMovement(aim.scale(1.5D));
        NECRON_SCYTHE_SKULL_TARGETS.put(skull.getUUID(), target.getUUID());
        if (!level.addFreshEntity(skull)) {
            NECRON_SCYTHE_SKULL_TARGETS.remove(skull.getUUID());
        }
    }

    /** Bypasses Defense and armor, including the custom player Health pool. */
    public static void applyScytheTrueDamage(ServerLevel level, LivingEntity target,
                                               DamageSource source, float damage) {
        // Soul Blade is explicitly true damage: do not reject targets because
        // their normal damage immunity blocks the synthetic damage source.
        if (damage <= 0.0F) return;
        if (MaxorEncounter.isMaxor(target) && !MaxorEncounter.canDamageMaxor()) return;
        if (target instanceof ServerPlayer defender) {
            SkyblockPlayerState state = SkyblockPlayerState.get(defender);
            state.markCombat();
            boolean defeated = state.applyTrueDamage(damage);
            DamageNumberHandler.show(level, defender, damage, false);
            if (defeated) {
                defender.setHealth(0.0F);
                defender.die(source);
            }
            return;
        }
        float actualDamage = Math.min(damage, target.getHealth());
        target.setHealth(Math.max(0.0F, target.getHealth() - damage));
        if (source.getEntity() instanceof ServerPlayer attacker) {
            MaxorEncounter.recordDirectDamage(target, attacker, actualDamage);
            StormEncounter.recordDirectDamage(target, attacker, actualDamage);
            GoldorEncounter.recordDirectDamage(target, attacker, actualDamage);
            NecronEncounter.recordDirectDamage(target, attacker, actualDamage);
        }
        float shownDamage = NecronEncounter.isNecron(target)
                ? (float) NecronEncounter.toLogicalDamage(damage)
                : GoldorEncounter.isGoldor(target)
                    ? (float) GoldorEncounter.toLogicalDamage(damage) : damage;
        DamageNumberHandler.show(level, target, shownDamage, false);
        if (target.getHealth() <= 0.0F) target.die(source);
    }

    private static void tickScytheSlash(ServerPlayer player, SlashState slash) {
        int tick = ++slash.age;
        if (tick == 1 || tick == 2 || tick == 3) {
            double first = -0.9 + (tick - 1) * 0.6;
            double second = first + 0.3;
            spawnSlashParticle(player, slash, first);
            spawnSlashParticle(player, slash, second);
        } else if (tick == 4) {
            spawnSlashParticle(player, slash, 0.75);
        } else if (tick == 5) {
            spawnSlashParticle(player, slash, 0.9);
        } else {
            ACTIVE_SLASHES.remove(player.getUUID());
        }
    }

    private static void spawnSlashParticle(ServerPlayer player, SlashState slash, double offset) {
        Vec3 point = slash.center.add(slash.right.scale(offset));
        ((ServerLevel) player.level()).sendParticles(ParticleTypes.END_ROD,
                point.x, point.y, point.z, 1, 0.0, 0.0, 0.0, 0.0);
    }

    private static final class SlashState {
        private final Vec3 center;
        private final Vec3 right;
        private int age;

        private SlashState(Vec3 center, Vec3 right) {
            this.center = center;
            this.right = right;
        }
    }

    /** Zombie Sword: heal the wielder for 5% of maximum custom Health. */
    private static void useZombieSword(ServerPlayer player) {
        if (!beginAbility(player, "zombie_sword", 50, 20)) return;
        SkyblockPlayerState state = SkyblockPlayerState.get(player);
        state.heal((int) Math.ceil(state.maximumHealth() * 0.05D));
        playSound(player, net.minecraft.sounds.SoundEvents.ZOMBIE_VILLAGER_CURE, 0.7F, 1.4F);
    }

    private static void useOrnateZombieSword(ServerPlayer player) {
        useHealingZombieSword(player, "ornate_zombie_sword", 100, 20,
                0.15D, 0.02D, 2.0D, 0.1D);
    }

    private static void useEmbellishedZombieSword(ServerPlayer player) {
        useHealingZombieSword(player, "embellished_zombie_sword", 300, 200,
                0.25D, 0.06D, 2.5D, 0.2D);
    }

    private static void useHealingZombieSword(ServerPlayer player, String abilityId, int manaCost,
                                               int cooldown, double selfFraction, double allyFraction,
                                               double baseRadius, double radiusPerIntelligenceDigit) {
        if (!beginAbility(player, abilityId, manaCost, cooldown)) return;
        ServerLevel level = (ServerLevel) player.level();
        SkyblockPlayerState ownState = SkyblockPlayerState.get(player);
        ownState.heal((int) Math.ceil(ownState.maximumHealth() * selfFraction));

        int intelligence = Math.max(0, ownState.stats().intelligence());
        int intelligenceDigits = Integer.toString(intelligence).length();
        double radius = baseRadius + intelligenceDigits * radiusPerIntelligenceDigit;
        double radiusSquared = radius * radius;
        AABB nearby = player.getBoundingBox().inflate(radius);
        for (ServerPlayer ally : level.getEntitiesOfClass(ServerPlayer.class, nearby,
                candidate -> candidate != player && candidate.isAlive()
                        && candidate.distanceToSqr(player) <= radiusSquared)) {
            SkyblockPlayerState allyState = SkyblockPlayerState.get(ally);
            allyState.heal((int) Math.ceil(allyState.maximumHealth() * allyFraction));
            ally.sendSystemMessage(Component.literal("You were healed by " + player.getName().getString() + "'s "
                    + (abilityId.equals("ornate_zombie_sword") ? "Ornate Zombie Sword" : "Embellished Zombie Sword") + "!")
                    .withStyle(style -> style.withColor(0x55FF55)));
        }

        ACTIVE_HEALING_RINGS.put(player.getUUID(),
                new HealingRingState(radius));
        playSound(player, net.minecraft.sounds.SoundEvents.ZOMBIE_VILLAGER_CURE, 0.9F, 1.25F);
    }

    /** Four hearts rise four blocks from the ground while rotating around the healing radius. */
    private static void tickHealingRing(ServerPlayer player, HealingRingState ring) {
        if (!(player.level() instanceof ServerLevel level)) {
            ACTIVE_HEALING_RINGS.remove(player.getUUID());
            return;
        }
        ring.age++;
        double progress = Math.min(1.0D, ring.age / 40.0D);
        double y = player.getY() + 0.08D + progress * 4.0D;
        // Two interleaved rings of four hearts rotate in opposite directions.
        // Half the previous angular speed makes the motion slower and smoother.
        double rotation = ring.age * (Math.PI / 40.0D);
        for (int i = 0; i < 4; i++) {
            double forwardAngle = rotation + i * (Math.PI / 2.0D);
            double forwardX = player.getX() + Math.cos(forwardAngle) * ring.radius;
            double forwardZ = player.getZ() + Math.sin(forwardAngle) * ring.radius;
            level.sendParticles(ParticleTypes.HEART, forwardX, y, forwardZ,
                    1, 0.0D, 0.0D, 0.0D, 0.0D);

            double reverseAngle = -rotation + (i + 0.5D) * (Math.PI / 2.0D);
            double reverseX = player.getX() + Math.cos(reverseAngle) * ring.radius;
            double reverseZ = player.getZ() + Math.sin(reverseAngle) * ring.radius;
            level.sendParticles(ParticleTypes.HEART, reverseX, y, reverseZ,
                    1, 0.0D, 0.0D, 0.0D, 0.0D);
        }
        if (ring.age >= 40) ACTIVE_HEALING_RINGS.remove(player.getUUID());
    }

    private static final class HealingRingState {
        private final double radius;
        private int age;
        private HealingRingState(double radius) {
            this.radius = radius;
        }
    }



    public static void showStatViewerMenu(ServerPlayer player) {
        player.sendSystemMessage(Component.literal("SkyBlock Menu").withStyle(style -> style.withColor(0xFFAA00).withBold(true)));
        player.sendSystemMessage(Component.literal("[Stats]").withStyle(style -> style.withColor(0x55FFFF).withUnderlined(true)
                .withClickEvent(new ClickEvent.RunCommand("/statviewer stats"))));
        player.sendSystemMessage(Component.literal("[Accessory Bag]").withStyle(style -> style.withColor(0x55FFFF).withUnderlined(true)
                .withClickEvent(new ClickEvent.RunCommand("/statviewer accessories"))));
        player.sendSystemMessage(Component.literal("[Levels]").withStyle(style -> style.withColor(0x55FFFF).withUnderlined(true)
                .withClickEvent(new ClickEvent.RunCommand("/statviewer levels"))));
        boolean enabled = SkyblockPlayerState.get(player).levelMessagesEnabled();
        player.sendSystemMessage(Component.literal("[Level-up Messages: " + (enabled ? "ON" : "OFF") + "]")
                .withStyle(style -> style.withColor(enabled ? 0x55FF55 : 0xFF5555)
                        .withUnderlined(true)
                        .withClickEvent(new ClickEvent.RunCommand("/statviewer togglelevelmessages"))));
        boolean keepInventory = SkyblockPlayerState.get(player).keepInventoryEnabled();
        player.sendSystemMessage(Component.literal("[Keep Inventory: " + (keepInventory ? "ON (-5% Stats)" : "OFF") + "]")
                .withStyle(style -> style.withColor(keepInventory ? 0x55FF55 : 0xFF5555)
                        .withUnderlined(true)
                        .withClickEvent(new ClickEvent.RunCommand("/statviewer togglekeepinventory"))));
        boolean autoPickup = SkyblockPlayerState.get(player).autoPickupEnabled();
        player.sendSystemMessage(Component.literal("[Auto Pickup: " + (autoPickup ? "ON" : "OFF") + "]")
                .withStyle(style -> style.withColor(autoPickup ? 0x55FF55 : 0xFF5555)
                        .withUnderlined(true)
                        .withClickEvent(new ClickEvent.RunCommand("/statviewer toggleautopickup"))));
    }

    public static void showLevels(ServerPlayer player) {
        SkyblockPlayerState state = SkyblockPlayerState.get(player);
        player.sendSystemMessage(Component.literal("Your Levels").withStyle(style -> style.withColor(0xFFAA00).withBold(true)));
        player.sendSystemMessage(Component.literal(state.combatExperience() + "/" + state.combatExperienceRequired() + " Combat xp (Level " + state.combatLevel() + ")"));
        player.sendSystemMessage(Component.literal(state.miningExperience() + "/" + state.miningExperienceRequired() + " Mining xp (Level " + state.miningLevel() + ")"));
        player.sendSystemMessage(Component.literal(state.farmingExperience() + "/" + state.farmingExperienceRequired() + " Farming xp (Level " + state.farmingLevel() + ")"));
        player.sendSystemMessage(Component.literal(state.levelExperience() + "/50 Player xp (Level " + state.level() + ")"));
    }

    /** Displays the same core stat categories exposed by the datapack viewer. */
    public static void showStats(ServerPlayer player) {
        SkyblockPlayerState state = SkyblockPlayerState.get(player);
        // Recalculate at click time so the currently held weapon is included,
        // even when the Stat Viewer itself is clicked from another inventory slot.
        SkyblockStats stats = state.applyPetStatBonuses(AccessoryBag.applyAdminRing(player, state.applyCategoryBonuses(
                SkyblockLevelBonuses.apply(VanillaWeaponStats.applyHeldWeapon(
                        ModArmorItems.getSkyblockStats(player), player.getMainHandItem()), state.level()))));
        stats = state.applyKeepInventoryPenalty(stats);
        SkyblockManaState mana = state.mana();
        player.sendSystemMessage(Component.literal("Your Stats").withStyle(style -> style.withColor(0xFFAA00).withBold(true)));
        player.sendSystemMessage(Component.literal("SkyBlock Level: " + state.level()
                + " (" + state.levelExperience() + "/" + state.levelExperienceRequired() + " XP)"));
        player.sendSystemMessage(Component.literal("Damage: " + String.format(java.util.Locale.ROOT, "%.0f", stats.calculateWeaponDamage(false) * state.damageMultiplier()
                * AccessoryBag.damageBonusMultiplier(player))));
        player.sendSystemMessage(Component.literal("Strength: " + stats.strength()));
        player.sendSystemMessage(Component.literal("Armor Strength: " + stats.armorStrength()));
        player.sendSystemMessage(Component.literal("Crit Chance: " + stats.critChance() + "%"));
        player.sendSystemMessage(Component.literal("Crit Damage: " + stats.critDamage() + "%"));
        player.sendSystemMessage(Component.literal("Maximum Mana: " + mana.maximumMana()));
        player.sendSystemMessage(Component.literal("Mana Regeneration: " + mana.regenerationPerSecond() + " / second"));
        player.sendSystemMessage(Component.literal("Defense: " + stats.defense()));
        player.sendSystemMessage(Component.literal("True Defense: " + state.activePet().trueDefenseBonus()));
        player.sendSystemMessage(Component.literal("Intelligence: " + stats.intelligence()));
        player.sendSystemMessage(Component.literal("Click here to open Accessory Bag")
                .withStyle(style -> style.withColor(0x55FFFF)
                        .withUnderlined(true)
                        .withClickEvent(new ClickEvent.RunCommand("/accessorybag"))));
    }

    /** Starts the ore scan using the tier of tracker held by the player. */
    private static void useOreTracker(ServerPlayer player, ItemStack stack) {
        int tier = stack.is(DatapackItems.ORE_TRACKER_5) ? 5
                : stack.is(DatapackItems.ORE_TRACKER_4) ? 4
                : stack.is(DatapackItems.ORE_TRACKER_3) ? 3
                : stack.is(DatapackItems.ORE_TRACKER_2) ? 2 : 1;
        if (!beginAbility(player, "ore_tracker_" + tier, 100, 600)) return;
        OreTrackerSearch.start(player, tier);
    }

    private static void activatePet(ServerPlayer player, SkyblockPlayerState.Pet pet) {
        SkyblockPlayerState.get(player).activatePet(player, pet);
        if (pet != SkyblockPlayerState.Pet.NONE) {
            player.sendSystemMessage(Component.literal(pet.name().replace('_', ' ') + " pet activated!"));
        }
    }


    /** Dragon breath excludes players, but otherwise hits all living entities. */
    private static boolean isValidTarget(LivingEntity entity, ServerPlayer caster) {
        return entity != caster && !(entity instanceof Player) && entity.isAlive();
    }

    /** The scythe's original selector can hit players, Endermen, and armor stands. */
    private static boolean isValidScytheTarget(LivingEntity entity, ServerPlayer caster) {
        return entity != caster && entity.isAlive();
    }

    /** Targets for implosion and scythe: other players can be hit too. */
    private static boolean isValidCombatTarget(LivingEntity entity, ServerPlayer caster) {
        String type = BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType()).getPath();
        return entity != caster && !type.equals("enderman")
                && !type.equals("armor_stand") && entity.isAlive();
    }

    /** Highest currently available damaging ability, using the exact ability formula. */
    public static double estimateHighestAbilityDamage(ServerPlayer player) {
        boolean hasHyperion = false;
        boolean hasAotd = false;
        for (int slot = 0; slot < player.getInventory().getContainerSize(); slot++) {
            var stack = player.getInventory().getItem(slot);
            if (stack.is(DatapackItems.HYPERION)) hasHyperion = true;
            if (stack.is(DatapackItems.AOTD)) hasAotd = true;
        }
        if (player.getOffhandItem().is(DatapackItems.HYPERION)) hasHyperion = true;
        if (player.getOffhandItem().is(DatapackItems.AOTD)) hasAotd = true;
        double best = 0.0D;
        if (hasAotd) best = Math.max(best, estimateAbilityDamage(player, 100.0D));
        if (hasHyperion) best = Math.max(best, estimateAbilityDamage(player, 200.0D));
        return best;
    }

    /** Expected damage using the same base/stat/pet/accessory/critical formula as abilities. */
    public static double estimateAbilityDamage(ServerPlayer player, double baseDamage) {
        SkyblockPlayerState state = SkyblockPlayerState.get(player);
        SkyblockStats stats = state.stats();
        double base = baseDamage + (stats.strength() + stats.armorStrength()) * 0.1D
                + stats.intelligence() * 0.2D;
        double damage = base * state.damageMultiplier()
                * AccessoryBag.damageBonusMultiplier(player);
        int chance = Math.max(0, Math.min(100, stats.critChance()));
        return damage * (1.0D + chance / 100.0D * (stats.criticalMultiplier() - 1.0D));
    }

    private static double abilityDamage(ServerPlayer player, LivingEntity target, double baseDamage) {
        SkyblockPlayerState state = SkyblockPlayerState.get(player);
        SkyblockStats stats = state.stats();
        double base = baseDamage + (stats.strength() + stats.armorStrength()) * 0.1
                + stats.intelligence() * 0.2;
        double damage = Math.round(base * state.damageMultiplier()
                * AccessoryBag.damageBonusMultiplier(player));

        int chance = Math.min(100, stats.critChance());
        if (chance > 0 && player.getRandom().nextInt(100) < chance) {
            damage *= stats.criticalMultiplier();
        }
        return damage;
    }

    private static void playSound(ServerPlayer player, net.minecraft.sounds.SoundEvent sound,
                                  float volume, float pitch) {
        player.level().playSound(null, player.blockPosition(), sound,
                net.minecraft.sounds.SoundSource.PLAYERS, volume, pitch);
    }
}
