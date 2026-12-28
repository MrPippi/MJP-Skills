package com.example.client;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.dialog.DialogScreen;

/**
 * Fills in and submits the dialogs of paper-dialog-ui. The server opens a page when asked in chat, and is told in chat
 * what the client saw, because only the client knows which screen is open and where its buttons are.
 */
final class DialogScenario {

    private static final int TIMEOUT_TICKS = 20 * 20;
    /** Long enough for a click to reach the server and for its answer to come back. */
    private static final int ROUND_TRIP = 20;

    private DialogScenario() {
    }

    static void play(ClientGameTestContext context) {
        form(context);
        confirm(context);
        pauseMenu(context);
        say(context, "done");
    }

    /** Saves once without a nickname, which the server refuses, and then with one. */
    private static void form(ClientGameTestContext context) {
        open(context, "form", "Save");
        Widgets.click(context, "Notifications");
        Widgets.click(context, "Radius", 1);
        Widgets.click(context, "Mode");
        context.takeScreenshot("dialog-form-filled");

        Screen first = context.computeOnClient(client -> client.gui.screen());
        Widgets.click(context, "Save");
        boolean[] closed = {false};
        context.waitFor(client -> {
            closed[0] |= !(client.gui.screen() instanceof DialogScreen<?>);
            return client.gui.screen() instanceof DialogScreen<?> && client.gui.screen() != first;
        }, TIMEOUT_TICKS);
        saw(context, "a refused form is redrawn without closing", !closed[0]);
        saw(context, "a refused form keeps the values", context.computeOnClient(client ->
                Widgets.find(client, "Mode: Safe").isPresent() && Widgets.find(client, "Radius: 10").isPresent()));

        Widgets.click(context, "Nickname");
        context.getInput().typeChars("Builder");
        context.waitTick();
        context.takeScreenshot("dialog-form-nickname");
        Widgets.click(context, "Save");
        context.waitTicks(ROUND_TRIP);
        saw(context, "a saved form closes", context.computeOnClient(client -> client.gui.screen() == null));
    }

    private static void confirm(ClientGameTestContext context) {
        open(context, "confirm", "Confirm");
        context.takeScreenshot("dialog-confirm");
        saw(context, "Confirm is to the right of Cancel", context.computeOnClient(client ->
                Widgets.find(client, "Confirm").orElseThrow().getX() > Widgets.find(client, "Cancel").orElseThrow().getX()));
        context.getInput().pressKey(InputConstants.KEY_ESCAPE);
        context.waitForScreen(null);
        context.waitTicks(ROUND_TRIP);

        open(context, "confirm-again", "Confirm");
        Widgets.click(context, "Confirm");
        context.waitForScreen(null);
        context.waitTicks(ROUND_TRIP);
    }

    /** The dialog the bootstrapper added to the menu behind Esc. */
    private static void pauseMenu(ClientGameTestContext context) {
        context.getInput().pressKey(InputConstants.KEY_ESCAPE);
        context.waitForScreen(PauseScreen.class);
        context.takeScreenshot("dialog-pause-menu");
        Widgets.click(context, "Server Menu");
        context.waitFor(client -> client.gui.screen() instanceof DialogScreen<?>, TIMEOUT_TICKS);
        context.takeScreenshot("dialog-server-menu");
        Widgets.click(context, "Spawn");
        context.waitTicks(ROUND_TRIP);
    }

    /** Asks the server for a page and waits until its button {@code label} is on the screen. */
    private static void open(ClientGameTestContext context, String page, String label) {
        say(context, "open " + page);
        context.waitFor(client -> onDialog(client, label), TIMEOUT_TICKS);
        context.waitTick();
    }

    private static boolean onDialog(Minecraft client, String label) {
        return client.gui.screen() instanceof DialogScreen<?> && Widgets.find(client, label).isPresent();
    }

    private static void saw(ClientGameTestContext context, String what, boolean value) {
        say(context, "saw " + value + " " + what);
    }

    private static void say(ClientGameTestContext context, String message) {
        context.runOnClient(client -> client.player.connection.sendChat(message));
        context.waitTicks(2);
    }
}
