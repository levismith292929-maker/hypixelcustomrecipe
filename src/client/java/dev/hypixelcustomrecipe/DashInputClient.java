package dev.hypixelcustomrecipe;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import org.lwjgl.glfw.GLFW;

/** Detects a fresh empty-hand right-click and explicitly requests the dash. */
public final class DashInputClient {
    private static boolean wasPressed;

    private DashInputClient() {}

    public static void initialize() {
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (client.player == null || client.getWindow() == null) {
                wasPressed = false;
                return;
            }

            long window = client.getWindow().handle();
            boolean rightPressed = GLFW.glfwGetMouseButton(window, GLFW.GLFW_MOUSE_BUTTON_RIGHT) == GLFW.GLFW_PRESS;
            boolean eligible = rightPressed && client.player.getMainHandItem().isEmpty()
                    && (client.player.isCrouching() || ModArmorItems.dashPieceCount(client.player) > 0);

            if (eligible && !wasPressed && ClientPlayNetworking.canSend(DashRequestPayload.TYPE)) {
                ClientPlayNetworking.send(new DashRequestPayload(true));
            }
            wasPressed = rightPressed;
        });
    }
}
