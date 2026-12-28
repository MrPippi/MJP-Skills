package com.example.client;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.DisconnectedScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.resolver.ServerAddress;

/** Joins the Paper server named by {@code -Dprobe.server} and plays the scenario {@code -Dprobe.scenario}. */
public final class ClientChecks implements FabricClientGameTest {

    private static final int JOIN_TIMEOUT_TICKS = 60 * 20;

    @Override
    public void runTest(ClientGameTestContext context) {
        String address = required("probe.server");
        String scenario = required("probe.scenario");
        join(context, address);
        switch (scenario) {
            case "shop-menu" -> ShopMenuScenario.play(context);
            case "dialogs" -> DialogScenario.play(context);
            default -> throw new IllegalArgumentException("Unknown client scenario: " + scenario);
        }
        // The probe judges what it saw and then stops the server
        context.waitForScreen(DisconnectedScreen.class);
        context.setScreen(TitleScreen::new);
    }

    private static void join(ClientGameTestContext context, String address) {
        context.runOnClient(client -> ConnectScreen.startConnecting(new TitleScreen(), client, ServerAddress.parseString(address),
                new ServerData("Runtime check", address, ServerData.Type.OTHER), false, null));
        context.waitFor(client -> client.player != null || client.gui.screen() instanceof DisconnectedScreen, JOIN_TIMEOUT_TICKS);
        if (context.computeOnClient(client -> client.player == null)) {
            context.takeScreenshot("refused");
            throw new IllegalStateException("The server refused the client; the reason is in the server log and the screenshot \"refused\"");
        }
    }

    private static String required(String property) {
        String value = System.getProperty(property, "");
        if (value.isBlank()) {
            throw new IllegalStateException("-D" + property + " is not set (run through scripts/runtime-check.mjs --client)");
        }
        return value;
    }
}
