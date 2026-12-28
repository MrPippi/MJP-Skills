package com.example.client;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ConfirmScreen;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.DisconnectedScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.resolver.ServerAddress;

/** Joins the Paper server named by {@code -Dprobe.server} and plays the scenario {@code -Dprobe.scenario}. */
public final class ClientChecks implements FabricClientGameTest {

    private static final int JOIN_TIMEOUT_TICKS = 60 * 20;
    private static final String PACK_PROMPT = "Custom items need this pack.";

    @Override
    public void runTest(ClientGameTestContext context) {
        String address = required("probe.server");
        String scenario = required("probe.scenario");
        boolean prompted = join(context, address);
        switch (scenario) {
            case "shop-menu" -> ShopMenuScenario.play(context);
            case "dialogs" -> DialogScenario.play(context);
            case "custom-menu" -> CustomMenuScenario.play(context);
            case "workstations" -> WorkstationScenario.play(context);
            case "resource-pack" -> ResourcePackScenario.play(context, prompted);
            default -> throw new IllegalArgumentException("Unknown client scenario: " + scenario);
        }
        // The probe judges what it saw and then stops the server. The broken pack already got the player kicked
        if (!scenario.equals("resource-pack")) {
            Chat.done(context);
        }
        context.waitForScreen(DisconnectedScreen.class);
        context.setScreen(TitleScreen::new);
    }

    /** Returns whether the server asked to install a resource pack with the message of the probe's config. */
    private static boolean join(ClientGameTestContext context, String address) {
        context.runOnClient(client -> ConnectScreen.startConnecting(new TitleScreen(), client, ServerAddress.parseString(address),
                new ServerData("Runtime check", address, ServerData.Type.OTHER), false, null));
        context.waitFor(client -> joinedOrRefused(client) || client.gui.screen() instanceof ConfirmScreen, JOIN_TIMEOUT_TICKS);
        boolean prompted = context.computeOnClient(client ->
                client.gui.screen() instanceof ConfirmScreen screen && screen.getNarrationMessage().getString().contains(PACK_PROMPT));
        if (context.computeOnClient(client -> client.gui.screen() instanceof ConfirmScreen)) {
            context.takeScreenshot("resource-pack-prompt");
            Widgets.click(context, "Proceed");
            context.waitFor(ClientChecks::joinedOrRefused, JOIN_TIMEOUT_TICKS);
        }
        if (context.computeOnClient(client -> client.player == null)) {
            context.takeScreenshot("refused");
            throw new IllegalStateException("The server refused the client; the reason is in the server log and the screenshot \"refused\"");
        }
        return prompted;
    }

    private static boolean joinedOrRefused(Minecraft client) {
        return client.player != null || client.gui.screen() instanceof DisconnectedScreen;
    }

    private static String required(String property) {
        String value = System.getProperty(property, "");
        if (value.isBlank()) {
            throw new IllegalStateException("-D" + property + " is not set (run through scripts/runtime-check.mjs --client)");
        }
        return value;
    }
}
