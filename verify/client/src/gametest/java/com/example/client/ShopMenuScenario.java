package com.example.client;

import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.gui.screens.inventory.ContainerScreen;
import net.minecraft.world.item.Items;

/** Real mouse and keyboard input on the paged shop menu of paper-chest-gui: nothing may be taken out of it. */
final class ShopMenuScenario {

    private static final int TIMEOUT_TICKS = 20 * 20;
    private static final int NEXT_PAGE_SLOT = 53;
    private static final Slots MENU = Slots.chest(6);

    private ShopMenuScenario() {
    }

    static void play(ClientGameTestContext context) {
        Chat.open(context, "shop");
        context.waitForScreen(ContainerScreen.class);
        context.waitFor(client -> Slots.item(client, 0).is(Items.DIAMOND), TIMEOUT_TICKS);
        context.takeScreenshot("shop-menu-page-1");
        MENU.tryToTake(context, 0);

        MENU.click(context, NEXT_PAGE_SLOT);
        context.waitFor(client -> Slots.item(client, 0).is(Items.EMERALD), TIMEOUT_TICKS);
        context.takeScreenshot("shop-menu-page-2");
        Slots.close(context);
    }
}
