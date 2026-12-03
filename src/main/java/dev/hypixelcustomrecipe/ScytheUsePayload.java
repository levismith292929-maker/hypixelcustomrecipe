package dev.hypixelcustomrecipe;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** Client request sent every tick while Necron's Scythe is held. */
public record ScytheUsePayload(boolean request) implements CustomPacketPayload {
    public static final Type<ScytheUsePayload> TYPE =
            new Type<>(Identifier.fromNamespaceAndPath("hypixel", "necron_scythe_use"));
    public static final StreamCodec<RegistryFriendlyByteBuf, ScytheUsePayload> CODEC =
            StreamCodec.of(
                    (buffer, value) -> buffer.writeBoolean(value.request()),
                    buffer -> new ScytheUsePayload(buffer.readBoolean())
            );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
