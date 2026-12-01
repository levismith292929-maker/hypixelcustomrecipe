package dev.hypixelcustomrecipe;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** Client-to-server start/stop signal for the DARK Roaring charge. */
public record RoaringChargePayload(boolean charging) implements CustomPacketPayload {
    public static final Type<RoaringChargePayload> TYPE =
            new Type<>(Identifier.fromNamespaceAndPath("hypixel", "roaring_charge"));
    public static final StreamCodec<RegistryFriendlyByteBuf, RoaringChargePayload> CODEC =
            StreamCodec.of(
                    (buffer, value) -> buffer.writeBoolean(value.charging()),
                    buffer -> new RoaringChargePayload(buffer.readBoolean())
            );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
