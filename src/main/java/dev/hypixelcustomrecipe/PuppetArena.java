package dev.hypixelcustomrecipe;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Property;

import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.zip.GZIPInputStream;

/** Places and restores the supplied 37x21x37 Puppet arena, with a barrier roof. */
public final class PuppetArena {
    private static final int WIDTH = 37;
    private static final int HEIGHT = 21;
    private static final int DEPTH = 37;
    private static final Map<BlockPos, BlockState> ORIGINAL = new LinkedHashMap<>();
    private static ServerLevel activeLevel;
    private static BlockPos origin;

    private PuppetArena() {}

    public static boolean build(ServerLevel world, BlockPos center) {
        if (activeLevel != null) restore();
        activeLevel = world;
        origin = center.offset(-(WIDTH / 2), 0, -(DEPTH / 2)).immutable();
        ORIGINAL.clear();

        try {
            // Snapshot the full structure volume and the roof layer before changing anything.
            for (int y = 0; y <= HEIGHT; y++) {
                for (int x = 0; x < WIDTH; x++) {
                    for (int z = 0; z < DEPTH; z++) {
                        BlockPos pos = origin.offset(x, y, z).immutable();
                        ORIGINAL.put(pos, world.getBlockState(pos));
                    }
                }
            }

            try (InputStream resource = PuppetArena.class.getResourceAsStream(
                    "/assets/hypixel/structures/puppet_arena.dat")) {
                if (resource == null) throw new IOException("Missing packaged Puppet arena data");
                try (DataInputStream in = new DataInputStream(new GZIPInputStream(resource))) {
                    byte[] magic = in.readNBytes(4);
                    if (magic.length != 4 || magic[0] != 'P' || magic[1] != 'U'
                            || magic[2] != 'P' || magic[3] != '1') {
                        throw new IOException("Invalid Puppet arena data header");
                    }

                    int paletteSize = in.readUnsignedShort();
                    BlockState[] palette = new BlockState[paletteSize];
                    for (int i = 0; i < paletteSize; i++) {
                        int length = in.readUnsignedShort();
                        String state = new String(in.readNBytes(length), StandardCharsets.UTF_8);
                        palette[i] = parseState(state);
                    }

                    int blockCount = in.readInt();
                    int index = 0;
                    for (int i = 0; i < blockCount; i++) {
                        int delta = readVarInt(in);
                        index += delta;
                        int stateId = in.readUnsignedByte();
                        if (stateId >= palette.length || index >= WIDTH * HEIGHT * DEPTH) {
                            throw new IOException("Puppet arena block entry is out of range");
                        }
                        int x = index % WIDTH;
                        int z = (index / WIDTH) % DEPTH;
                        int y = index / (WIDTH * DEPTH);
                        world.setBlock(origin.offset(x, y, z), palette[stateId], 3);
                    }
                }
            }

            // The template is 21 blocks tall; seal the entire top with barriers.
            int roofY = origin.getY() + HEIGHT;
            for (int x = 0; x < WIDTH; x++) {
                for (int z = 0; z < DEPTH; z++) {
                    BlockPos roof = origin.offset(x, HEIGHT, z).immutable();
                    world.setBlock(roof, Blocks.BARRIER.defaultBlockState(), 3);
                }
            }
            return true;
        } catch (Exception exception) {
            HypixelCustomRecipe.LOGGER.error("Could not build the Puppet arena", exception);
            restore();
            return false;
        }
    }

    private static int readVarInt(DataInputStream in) throws IOException {
        int value = 0;
        int shift = 0;
        int next;
        do {
            next = in.readUnsignedByte();
            value |= (next & 0x7F) << shift;
            shift += 7;
            if (shift > 28) throw new IOException("Invalid Puppet arena position delta");
        } while ((next & 0x80) != 0);
        return value;
    }

    private static BlockState parseState(String serialized) {
        int propertiesStart = serialized.indexOf('[');
        String blockId = propertiesStart < 0 ? serialized : serialized.substring(0, propertiesStart);
        var block = BuiltInRegistries.BLOCK.getValue(Identifier.parse(blockId));
        if (block == null) return Blocks.AIR.defaultBlockState();

        BlockState state = block.defaultBlockState();
        if (propertiesStart < 0 || !serialized.endsWith("]")) return state;
        String properties = serialized.substring(propertiesStart + 1, serialized.length() - 1);
        for (String entry : properties.split(",")) {
            String[] pair = entry.split("=", 2);
            if (pair.length != 2) continue;
            Property<?> property = block.getStateDefinition().getProperty(pair[0]);
            if (property != null) state = applyProperty(state, property, pair[1]);
        }
        return state;
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    private static BlockState applyProperty(BlockState state, Property property, String value) {
        Optional parsed = property.getValue(value);
        if (parsed.isEmpty()) return state;
        return state.setValue(property, (Comparable) parsed.get());
    }

    public static void restore() {
        if (activeLevel == null) return;
        for (Map.Entry<BlockPos, BlockState> entry : ORIGINAL.entrySet()) {
            activeLevel.setBlock(entry.getKey(), entry.getValue(), 3);
        }
        ORIGINAL.clear();
        activeLevel = null;
        origin = null;
    }
}
