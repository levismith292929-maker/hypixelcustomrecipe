package dev.hypixelcustomrecipe;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import org.lwjgl.glfw.GLFW;

/** Sends an empty-hand dash request; the server chooses the strongest available dash. */
public final class DashInputClient {
    private static boolean wasPressed;
    private static boolean wasScytheHeld;

    private DashInputClient() {}

    public static void initialize() {
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (client.player == null || client.getWindow() == null) {
                wasPressed = false;
                wasScytheHeld = false;
                return;
            }

            long window = client.getWindow().handle();
            boolean rightPressed = GLFW.glfwGetMouseButton(window, GLFW.GLFW_MOUSE_BUTTON_RIGHT) == GLFW.GLFW_PRESS;
            boolean eligible = rightPressed && client.player.getMainHandItem().isEmpty();
            boolean scytheHeld = rightPressed
                    && client.player.getMainHandItem().is(DatapackItems.NECRONS_SCYTHE);

            if (eligible && !wasPressed && ClientPlayNetworking.canSend(DashRequestPayload.TYPE)) {
                ClientPlayNetworking.send(new DashRequestPayload(true));
            }
            // Send every tick while held: up to 20 scythe strikes per second.
            // The initial click is handled by UseItemCallback on the server.
            // Begin packet repeats on the next tick to avoid a double first strike.
            if (scytheHeld && wasScytheHeld && ClientPlayNetworking.canSend(ScytheUsePayload.TYPE)) {
                ClientPlayNetworking.send(new ScytheUsePayload(true));
            }
            wasScytheHeld = scytheHeld;
            wasPressed = rightPressed;
        });
    }
}
