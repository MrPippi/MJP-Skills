package com.example.client;

import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.gui.screens.inventory.ContainerScreen;
import net.minecraft.world.item.Items;

/** Tries to take items out of the menu of nms-custom-menu and to leave items in it. */
final class CustomMenuScenario {

    private static final int TIMEOUT_TICKS = 20 * 20;
    private static final Slots MENU = Slots.chest(3);

    private CustomMenuScenario() {
    }

    static void play(ClientGameTestContext context) {
        Chat.open(context, "menu");
        context.waitForScreen(ContainerScreen.class);
        context.waitFor(client -> Slots.item(client, 0).is(Items.DIAMOND), TIMEOUT_TICKS);
        context.takeScreenshot("custom-menu");
        MENU.tryToTake(context, 0);

        // Every click is cancelled, so the server puts a stack on the cursor
        Chat.open(context, "cursor");
        context.waitFor(client -> client.player.containerMenu.getCarried().is(Items.DIRT), TIMEOUT_TICKS);
        MENU.drag(context, 9, 10, 11);
        Slots.close(context);
    }
}
