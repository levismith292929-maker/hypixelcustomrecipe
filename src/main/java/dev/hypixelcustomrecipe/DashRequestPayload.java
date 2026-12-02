package dev.hypixelcustomrecipe;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** Explicit client request for an empty-hand dash. */
public record DashRequestPayload(boolean request) implements CustomPacketPayload {
    public static final Type<DashRequestPayload> TYPE =
            new Type<>(Identifier.fromNamespaceAndPath("hypixel", "dash_request"));
    public static final StreamCodec<RegistryFriendlyByteBuf, DashRequestPayload> CODEC =
            StreamCodec.of(
                    (buffer, value) -> buffer.writeBoolean(value.request()),
                    buffer -> new DashRequestPayload(buffer.readBoolean())
            );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
