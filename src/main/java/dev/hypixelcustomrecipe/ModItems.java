package dev.hypixelcustomrecipe;

import com.google.common.collect.ImmutableMultimap;
import com.mojang.authlib.GameProfile;
import com.mojang.authlib.properties.Property;
import com.mojang.authlib.properties.PropertyMap;
import eu.pb4.polymer.core.api.item.SimplePolymerItem;
import net.fabricmc.fabric.api.networking.v1.context.PacketContext;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ResolvableProfile;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.entity.EquipmentSlotGroup;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.UUID;

public final class ModItems {
    private static final String ITEM_NAMESPACE = "hypixel";

    public static final Item OLD_DRAGON_FRAGMENT = registerTexturedFragment(
            "old_dragon_fragment", "Old Dragon Fragment",
            "7aa09ad177fbccc53fa316cc04bdd2c9366baed889df76c5a29defea8170def5"
    );
    public static final Item PROTECTOR_DRAGON_FRAGMENT = registerTexturedFragment(
            "protector_dragon_fragment", "Protector Dragon Fragment",
            "48de339af63a229c9238d027e47f53eeb56141a419f51b35c31ea1494b435dd3"
    );
    public static final Item WISE_DRAGON_FRAGMENT = registerTexturedFragment(
            "wise_dragon_fragment", "Wise Dragon Fragment",
            "1d7620b2e4934963bb12508310d05494c067dc33e008cecf2cd7b4549654fab3"
    );
    public static final Item YOUNG_DRAGON_FRAGMENT = registerTexturedFragment(
            "young_dragon_fragment", "Young Dragon Fragment",
            "4b5bd6b64e8bd6c58f5cd1e79a5502d4448bafc006d2fe0568f6a0d6b86d449e"
    );
    public static final Item STRONG_DRAGON_FRAGMENT = registerTexturedFragment(
            "strong_dragon_fragment", "Strong Dragon Fragment",
            "6ee32fbd4c7b03b869078aa1f493a390e6e13b461d613707eafb326dbcd2b4b5"
    );
    public static final Item UNSTABLE_DRAGON_FRAGMENT = registerTexturedFragment(
            "unstable_dragon_fragment", "Unstable Dragon Fragment",
            "98228c234c3903c512a5a0aa45260e7b567e0e20eefc7d561ccec97b295871af"
    );
    public static final Item SUPERIOR_DRAGON_FRAGMENT = registerTexturedFragment(
            "superior_dragon_fragment", "Superior Dragon Fragment",
            "6f89b150be9c4c5249f355f68ea0c4391300a9be1f260d750fc35a1817ad796e"
    );

    public static final Item VOID_FRAGMENT = registerVoidMaterialHead(
            "void_fragment", "Void Fragment",
            "eyJ0ZXh0dXJlcyI6eyJTS0lOIjp7InVybCI6Imh0dHA6Ly90ZXh0dXJlcy5taW5lY3JhZnQubmV0L3RleHR1cmUvNzlmY2Y2M2I4OGQwY2FkMDgyZGMyMzgzM2FjMjFiN2IwYWZkNGM3ZWExNDcxMWVlYmRlZDYwNTczNDBkODM5NCJ9fX0=", 119280
    );
    public static final Item VOID_SHARD = registerVoidMaterialHead(
            "void_shard", "Void Shard",
            "eyJ0ZXh0dXJlcyI6eyJTS0lOIjp7InVybCI6Imh0dHA6Ly90ZXh0dXJlcy5taW5lY3JhZnQubmV0L3RleHR1cmUvNjIwMWFlMWE4YTA0ZGY1MjY1NmY1ZTQ4MTNlMWZiY2Y5Nzg3N2RiYmZiYzQyNjhkMDQzMTZkNmY5Zjc1MyJ9fX0=", 14324
    );
    public static final Item FINE_VOID_SHARD = registerVoidMaterialHead(
            "fine_void_shard", "Refined Void Shard",
            "eyJ0ZXh0dXJlcyI6eyJTS0lOIjp7InVybCI6Imh0dHA6Ly90ZXh0dXJlcy5taW5lY3JhZnQubmV0L3RleHR1cmUvMTFhM2Y4ZjFiZjk1MDFlOGY4ZDRiYmMzMTJhNjEzNGVjMjEwOWZmMTkxZWJhOTRiMDYwNzhkMjNhYzYyZDg5NCJ9fX0=", 79604
    );
    public static final Item PURE_VOID_SHARD = registerVoidMaterialHead(
            "pure_void_shard", "Pure Void Shard",
            "eyJ0ZXh0dXJlcyI6eyJTS0lOIjp7InVybCI6Imh0dHA6Ly90ZXh0dXJlcy5taW5lY3JhZnQubmV0L3RleHR1cmUvZjcyYWM2YTM0YWU1NWRhNjk2MGI4ZWRmZDAzYmJiNTliOTY5ZTkxZjVmMWJlOTRmMDVlZTFlZDU5YjEwZjBlOSJ9fX0=", 98860
    );
    public static final Item DARKNESS = registerDarkness(
            "darkness", "eyJ0ZXh0dXJlcyI6eyJTS0lOIjp7InVybCI6Imh0dHA6Ly90ZXh0dXJlcy5taW5lY3JhZnQubmV0L3RleHR1cmUvZmE1N2Y1NTAzMmI1OTJlMGJmY2MyNTI1NzJiZDI1MzU4MjhkYzlkNTQwMWY4Njk1MTVmZWJhYzNhNmFmMjY2OCJ9fX0="
    );
    public static final Item SOUL_SHARD = registerTexturedHeadFromValue(
            "soul_shard", "Soul Shard",
            "eyJ0ZXh0dXJlcyI6eyJTS0lOIjp7InVybCI6Imh0dHA6Ly90ZXh0dXJlcy5taW5lY3JhZnQubmV0L3RleHR1cmUvNTRiOGYzZGJlYTA4YjM2NDA1NTU3MjljMzJkNzQ2MWFhNDllZTIyOWI5ZDZiYjliYTNjOTA3ZmRjNDVmYTk1MiJ9fX0=", 64,
            "A rare drop from Voidridden creatures."
    );
    public static final Item SOUL = registerTexturedHeadFromValue(
            "soul", "Soul",
            "eyJ0ZXh0dXJlcyI6eyJTS0lOIjp7InVybCI6Imh0dHA6Ly90ZXh0dXJlcy5taW5lY3JhZnQubmV0L3RleHR1cmUvZjM4ZmU5MjAzNzU3NTkwNjU1YWNkNzUzM2IzY2ZmNGUwNjBjNjVhMmEzZDE5NWNiYWNmZWJhYzEyODcyMDhmMyJ9fX0=", 64,
            "A soul formed from the power of the Void."
    );

    public static final Item NECRON_CORE = registerNecronCore();
    public static final Item WITHER_ALTAR = register("wither_altar", "Wither Altar", Items.WITHER_SKELETON_SKULL, 1);
    public static final Item GRAPPLING_HOOK = registerGrapplingHook();

    // Star-upgrade materials. Each shard is used for its matching anvil upgrade.
    public static final Item STAR_SHARD_1 = registerTexturedHeadFromValue(
            "star_shard1", "Star Shard 1",
            "eyJ0ZXh0dXJlcyI6eyJTS0lOIjp7InVybCI6Imh0dHA6Ly90ZXh0dXJlcy5taW5lY3JhZnQubmV0L3RleHR1cmUvNjEzNjcyNDc0NWM4YzlhYmM3NWNkZjIyMDVmMmNkMWQzM2U2YmZlZmE0MTVmOTk1YmU3NjkyMjkxMjE2OWVjOSJ9fX0=", 64,
            "Used to upgrade non-vanilla armor to 1 star in an anvil."
    );
    public static final Item STAR_SHARD_2 = registerTexturedHeadFromValue(
            "star_shard2", "Star Shard 2",
            "eyJ0ZXh0dXJlcyI6eyJTS0lOIjp7InVybCI6Imh0dHA6Ly90ZXh0dXJlcy5taW5lY3JhZnQubmV0L3RleHR1cmUvZDcxYjk1NGU4OWFlZDE1NmY5MGZhZmNlNmRjNzc4OGFjNzZiNjQ2NmNlY2NhM2E0ZjRlYzFlNDYzZWI5MTRhMSJ9fX0=", 64,
            "Used to upgrade non-vanilla armor to 2 stars in an anvil."
    );
    public static final Item STAR_SHARD_3 = registerTexturedHeadFromValue(
            "star_shard3", "Star Shard 3",
            "eyJ0ZXh0dXJlcyI6eyJTS0lOIjp7InVybCI6Imh0dHA6Ly90ZXh0dXJlcy5taW5lY3JhZnQubmV0L3RleHR1cmUvNzFjODA0MjUyN2Y4MWM4ZTI5M2UyODEwMTEzNDg5ZjQzOTRjYzZlZmUxNWQxYWZhYzQzMTU3MWM3M2I2MmRjNCJ9fX0=", 64,
            "Used to upgrade non-vanilla armor to 3 stars in an anvil."
    );

    // Unique item ID so the AOTV recipe can require an AOTE,
    // rather than accepting any ordinary diamond sword.
    public static final Item AOTE = registerUnstackable("aote", "Aspect of the End", Items.DIAMOND_SWORD,
            "Ability: Instant Transmission  RIGHT CLICK",
            "Teleports you 5 blocks in the direction you are facing.",
            "Mana Cost: 15",
            "Cooldown: 2 ticks");

    public static final Item MINING_SACK = registerItemOnlyTexturedHead("mining_sack", "Mining Sack", "915fcebbbe02fdb72acd2095d9edfcea095e604b3682db88963b5b83b2939b67", 1, "Stores ores, stone, quartz, and netherite.", "Auto-collects matching drops.", "Right-click to view and withdraw.", "Click the chest icon to deposit matching inventory items.");
    public static final Item COMBAT_SACK = registerItemOnlyTexturedHead("combat_sack", "Combat Sack", "1c13c4774c82c07071e6d1408717b1e3eac56186042a5803fc174452e32a254a", 1, "Stores combat drops and loot.", "Automatically collects matching drops.", "Right-click to view and withdraw items.", "Click the chest icon to deposit matching inventory items.");
    public static final Item FARMING_SACK = registerItemOnlyTexturedHead("farming_sack", "Farming Sack", "ef835b8941fe319931749b87fe8e84c5d1f4a271b5fbce5e700a60004d881f79", 1, "Stores crops, seeds, and farming materials.", "Automatically collects matching drops.", "Right-click to view and withdraw items.", "Click the chest icon to deposit matching inventory items.");
    public static final Item DEEP_POCKET = registerDeepPocket();

    private ModItems() {
    }

    private static Item registerGrapplingHook() {
        ResourceKey<Item> key = ResourceKey.create(Registries.ITEM,
                Identifier.fromNamespaceAndPath(ITEM_NAMESPACE, "grappling_hook"));
        Identifier model = Identifier.fromNamespaceAndPath(ITEM_NAMESPACE, "grappling_hook");
        Item.Properties properties = new Item.Properties()
                .setId(key)
                .stacksTo(1)
                .component(DataComponents.CUSTOM_NAME,
                        ItemFormatting.name("Grappling Hook", ItemFormatting.rarityColor("grappling_hook")))
                .component(DataComponents.ITEM_MODEL, model)
                .component(DataComponents.LORE, new ItemLore(java.util.List.of(
                        ItemFormatting.lore("Right-click to launch a grappling hook."),
                        ItemFormatting.lore("Pulls you toward the block it catches."),
                        ItemFormatting.lore("Range: 20 blocks"),
                        ItemFormatting.lore("Mana Cost: 100"),
                        ItemFormatting.lore("Cooldown: 0.75 seconds"))));
        return Registry.register(BuiltInRegistries.ITEM, key,
                new TexturedPolymerItem(properties, Items.FISHING_ROD, model));
    }

    private static Item registerDeepPocket() {
        ResourceKey<Item> key = ResourceKey.create(Registries.ITEM,
                Identifier.fromNamespaceAndPath(ITEM_NAMESPACE, "deep_pocket"));
        Item.Properties properties = new Item.Properties()
                .setId(key)
                .stacksTo(1)
                .component(DataComponents.CUSTOM_NAME,
                        ItemFormatting.name("Deep Pocket", ItemFormatting.rarityColor("deep_pocket")))
                .component(DataComponents.LORE, new ItemLore(java.util.List.of(
                        ItemFormatting.lore("Right-click to open your personal pocket."),
                        ItemFormatting.lore("Stores up to 72 item stacks across two pages."),
                        ItemFormatting.lore("All Deep Pockets share the same storage."))));
        return Registry.register(BuiltInRegistries.ITEM, key,
                new SimplePolymerItem(properties, Items.BUNDLE));
    }

    private static Item registerDarkness(String path, String textureValue) {
        ResourceKey<Item> key = ResourceKey.create(Registries.ITEM,
                Identifier.fromNamespaceAndPath(ITEM_NAMESPACE, path));
        Property texture = new Property("textures", textureValue);
        PropertyMap properties = new PropertyMap(ImmutableMultimap.of("textures", texture));
        GameProfile profile = new GameProfile(
                UUID.nameUUIDFromBytes(("hypixel:" + path).getBytes(StandardCharsets.UTF_8)),
                "Hypixel", properties);
        Item.Properties itemProperties = new Item.Properties().setId(key).stacksTo(64)
                .component(DataComponents.CUSTOM_NAME, Component.literal("Darkness").withStyle(style -> style
                        .withColor(net.minecraft.ChatFormatting.GOLD).withUnderlined(true)
                        .withBold(true).withItalic(false)))
                .component(DataComponents.PROFILE, ResolvableProfile.createResolved(profile));
        Item item = new SimplePolymerItem(itemProperties, Items.PLAYER_HEAD) {
            @Override
            public void modifyBasePolymerItemStack(ItemStack out, ItemStack stack, PacketContext context,
                                                    HolderLookup.Provider lookup) {
                var skullProfile = stack.get(DataComponents.PROFILE);
                if (skullProfile != null) out.set(DataComponents.PROFILE, skullProfile);
            }
        };
        return Registry.register(BuiltInRegistries.ITEM, key, item);
    }

    private static Item registerMaterialItem(String path, String displayName, Item fallback, boolean glint) {
        ResourceKey<Item> key = ResourceKey.create(Registries.ITEM,
                Identifier.fromNamespaceAndPath(ITEM_NAMESPACE, path));
        Item.Properties properties = new Item.Properties().setId(key).stacksTo(64)
                .component(DataComponents.CUSTOM_NAME, ItemFormatting.name(displayName, ItemFormatting.rarityColor(path)))
                .component(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, glint);
        Item item = new SimplePolymerItem(properties, fallback);
        return Registry.register(BuiltInRegistries.ITEM, key, item);
    }

    private static Item registerNecronCore() {
        return registerTexturedHead(
                "necron_core",
                "Necron Core",
                "ce0dcf6dda85c95d7a9476f5148db195d89b7c2b41e2ec80adc822c6a9cbce17",
                64
        );
    }

    private static Item registerTexturedFragment(String path, String displayName, String textureHash) {
        return registerTexturedHead(path, displayName, textureHash, 64);
    }

    private static Item registerTexturedHead(String path, String displayName, String textureHash, int maxStackSize) {
        String textureJson = "{\"textures\":{\"SKIN\":{\"url\":\"http://textures.minecraft.net/texture/"
                + textureHash + "\"}}}";
        String textureValue = Base64.getEncoder().encodeToString(textureJson.getBytes(StandardCharsets.UTF_8));
        return registerTexturedHeadFromValue(path, displayName, textureValue, maxStackSize);
    }

    private static Item registerItemOnlyTexturedHead(String path, String displayName, String textureHash,
                                                          int maxStackSize, String... loreLines) {
        String textureJson = "{\"textures\":{\"SKIN\":{\"url\":\"http://textures.minecraft.net/texture/"
                + textureHash + "\"}}}";
        String textureValue = Base64.getEncoder().encodeToString(textureJson.getBytes(StandardCharsets.UTF_8));
        return registerTexturedHeadFromValue(path, displayName, textureValue, maxStackSize,
                String.join("\n", loreLines));
    }

    private static Item registerTexturedHead(String path, String displayName, String textureHash,
                                             int maxStackSize, String... loreLines) {
        String textureJson = "{\"textures\":{\"SKIN\":{\"url\":\"http://textures.minecraft.net/texture/"
                + textureHash + "\"}}}";
        String textureValue = Base64.getEncoder().encodeToString(textureJson.getBytes(StandardCharsets.UTF_8));
        return registerTexturedHeadFromValue(path, displayName, textureValue, maxStackSize,
                String.join("\\n", loreLines));
    }

    private static Item registerVoidMaterialHead(String path, String displayName, String textureValue, int customHeadId) {
        // Keep the custom head ID internal; it is not player-facing item lore.
        return registerTexturedHeadFromValue(path, displayName, textureValue, 64);
    }

    private static Item registerTexturedHeadFromValue(String path, String displayName, String textureValue, int maxStackSize) {
        return registerTexturedHeadFromValue(path, displayName, textureValue, maxStackSize, null);
    }

    private static boolean isStarShard(String path) {
        return path.equals("star_shard1") || path.equals("star_shard2") || path.equals("star_shard3");
    }

    private static boolean isVoidMaterial(String path) {
        return path.equals("void_fragment") || path.equals("void_shard")
                || path.equals("fine_void_shard") || path.equals("pure_void_shard");
    }

    private static int voidMaterialHeadId(String path) {
        return switch (path) {
            case "void_fragment" -> 119280;
            case "void_shard" -> 14324;
            case "fine_void_shard" -> 79604;
            case "pure_void_shard" -> 98860;
            default -> throw new IllegalArgumentException("Not a Void material: " + path);
        };
    }

    private static Item registerTexturedHeadFromValue(String path, String displayName, String textureValue,
                                                       int maxStackSize, String description) {
        ResourceKey<Item> key = ResourceKey.create(
                Registries.ITEM,
                Identifier.fromNamespaceAndPath(ITEM_NAMESPACE, path)
        );
        Property texture = new Property("textures", textureValue);
        PropertyMap properties = new PropertyMap(ImmutableMultimap.of("textures", texture));
        GameProfile profile = new GameProfile(
                UUID.nameUUIDFromBytes(("hypixel:" + path).getBytes(StandardCharsets.UTF_8)),
                "Hypixel",
                properties
        );

        Item.Properties itemProperties = new Item.Properties()
                .setId(key)
                .stacksTo(maxStackSize)
                .component(DataComponents.CUSTOM_NAME, isVoidMaterial(path)
                        ? ItemFormatting.name(displayName, net.minecraft.ChatFormatting.WHITE)
                        : isStarShard(path)
                                ? Component.literal(displayName).withStyle(style -> style
                                        .withColor(net.minecraft.ChatFormatting.GOLD)
                                        .withBold(true)
                                        .withUnderlined(true)
                                        .withItalic(false))
                                : ItemFormatting.name(displayName, ItemFormatting.rarityColor(path)))
                .component(DataComponents.PROFILE, ResolvableProfile.createResolved(profile));
        if (isVoidMaterial(path)) {
            // Void materials intentionally have no lore.
        } else if (description != null) {
            itemProperties.component(DataComponents.LORE, new ItemLore(java.util.List.of(
                    ItemFormatting.lore(description))));
        }
        Item item = new SimplePolymerItem(itemProperties, Items.PLAYER_HEAD) {
            @Override
            public void modifyBasePolymerItemStack(ItemStack out, ItemStack stack, PacketContext context, HolderLookup.Provider lookup) {
                ResolvableProfile skullProfile = stack.get(DataComponents.PROFILE);
                if (skullProfile != null) {
                    out.set(DataComponents.PROFILE, skullProfile);
                }
                // Polymer sends a vanilla player-head fallback to clients. Copy the
                // dynamic glint component onto that fallback stack as well.
                Boolean glint = stack.get(DataComponents.ENCHANTMENT_GLINT_OVERRIDE);
                if (glint != null) {
                    out.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, glint);
                }
            }
        };

        return Registry.register(BuiltInRegistries.ITEM, key, item);
    }

    private static ItemAttributeModifiers diamondSwordAttributes() {
        // Do not create a default ItemStack while the item registry is still binding components.
        // These are the vanilla diamond sword's main-hand modifiers.
        return ItemAttributeModifiers.EMPTY
                .withModifierAdded(
                        Attributes.ATTACK_DAMAGE,
                        new AttributeModifier(
                                Identifier.fromNamespaceAndPath("minecraft", "base_attack_damage"),
                                6.0,
                                AttributeModifier.Operation.ADD_VALUE
                        ),
                        EquipmentSlotGroup.MAINHAND
                )
                .withModifierAdded(
                        Attributes.ATTACK_SPEED,
                        new AttributeModifier(
                                Identifier.fromNamespaceAndPath("minecraft", "base_attack_speed"),
                                -2.4,
                                AttributeModifier.Operation.ADD_VALUE
                        ),
                        EquipmentSlotGroup.MAINHAND
                );
    }

    private static Item register(String path, String displayName, Item vanillaFallback) {
        return register(path, displayName, vanillaFallback, 64);
    }

    private static Item registerUnstackable(String path, String displayName, Item vanillaFallback,
                                             String... loreLines) {
        ResourceKey<Item> key = ResourceKey.create(
                Registries.ITEM,
                Identifier.fromNamespaceAndPath(ITEM_NAMESPACE, path)
        );
        Item.Properties properties = new Item.Properties()
                .setId(key)
                .stacksTo(1)
                .enchantable(15)
                .component(DataComponents.CUSTOM_NAME, ItemFormatting.name(displayName, ItemFormatting.rarityColor(path)))
                .component(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true)
                .component(DataComponents.ATTRIBUTE_MODIFIERS, diamondSwordAttributes())
                .component(DataComponents.ITEM_MODEL, Identifier.fromNamespaceAndPath(ITEM_NAMESPACE, path));
        if (loreLines.length > 0) {
            ItemLore lore = new ItemLore(java.util.Arrays.stream(loreLines)
                    .<Component>map(ItemFormatting::lore).toList());
            properties.component(DataComponents.LORE, lore);
        }
        Item item = new TexturedPolymerItem(
                properties,
                vanillaFallback,
                Identifier.fromNamespaceAndPath(ITEM_NAMESPACE, path)
        );
        return Registry.register(BuiltInRegistries.ITEM, key, item);
    }

    private static Item register(String path, String displayName, Item vanillaFallback, int maxStackSize) {
        ResourceKey<Item> key = ResourceKey.create(
                Registries.ITEM,
                Identifier.fromNamespaceAndPath(ITEM_NAMESPACE, path)
        );
        Item item = new SimplePolymerItem(
                new Item.Properties()
                        .setId(key)
                        .stacksTo(maxStackSize)
                        .component(DataComponents.CUSTOM_NAME, Component.literal(displayName)),
                vanillaFallback
        );
        return Registry.register(BuiltInRegistries.ITEM, key, item);
    }

    public static void initialize() {
        // Referencing this class initializes and registers all item fields.
    }
}
