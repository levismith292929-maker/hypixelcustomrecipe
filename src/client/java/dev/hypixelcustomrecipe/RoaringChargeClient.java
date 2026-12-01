package dev.hypixelcustomrecipe;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.minecraft.client.Minecraft;
import org.lwjgl.glfw.GLFW;

/** Detects the Shift + Alt + held right-click chord and reports its edges. */
public final class RoaringChargeClient {
    private static boolean wasCharging;

    private RoaringChargeClient() {}

    public static void initialize() {
        PayloadTypeRegistry.serverboundPlay().register(RoaringChargePayload.TYPE, RoaringChargePayload.CODEC);
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (client.player == null || client.getWindow() == null) {
                if (wasCharging && ClientPlayNetworking.canSend(RoaringChargePayload.TYPE)) {
                    ClientPlayNetworking.send(new RoaringChargePayload(false));
                }
                wasCharging = false;
                return;
            }

            long window = client.getWindow().handle();
            boolean shift = down(window, GLFW.GLFW_KEY_LEFT_SHIFT) || down(window, GLFW.GLFW_KEY_RIGHT_SHIFT);
            boolean alt = down(window, GLFW.GLFW_KEY_LEFT_ALT) || down(window, GLFW.GLFW_KEY_RIGHT_ALT);
            boolean rightClick = GLFW.glfwGetMouseButton(window, GLFW.GLFW_MOUSE_BUTTON_RIGHT) == GLFW.GLFW_PRESS;
            boolean charging = shift && alt && rightClick;

            if (charging != wasCharging && ClientPlayNetworking.canSend(RoaringChargePayload.TYPE)) {
                ClientPlayNetworking.send(new RoaringChargePayload(charging));
            }
            wasCharging = charging;
        });
    }

    private static boolean down(long window, int key) {
        return GLFW.glfwGetKey(window, key) == GLFW.GLFW_PRESS;
    }
}
