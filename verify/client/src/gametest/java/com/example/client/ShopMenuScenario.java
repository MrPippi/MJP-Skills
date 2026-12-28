package com.example.client;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.ContainerScreen;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;

/** Real mouse and keyboard input on the paged shop menu of paper-chest-gui: nothing may be taken out of it. */
final class ShopMenuScenario {

    private static final int TIMEOUT_TICKS = 20 * 20;
    /** Longer than the menu's click debounce, plus the round trip to the server. */
    private static final int BETWEEN_CLICKS = 10;
    private static final int ROWS = 6;
    private static final int NEXT_PAGE_SLOT = 53;
    private static final int SCREEN_WIDTH = 176;
    private static final int SCREEN_HEIGHT = 114 + ROWS * 18;

    private ShopMenuScenario() {
    }

    static void play(ClientGameTestContext context) {
        context.waitForScreen(ContainerScreen.class);
        context.waitFor(client -> itemIn(client, 0) == Items.DIAMOND, TIMEOUT_TICKS);
        context.takeScreenshot("shop-menu-page-1");

        moveTo(context, 0);
        context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
        context.waitTicks(BETWEEN_CLICKS);

        context.getInput().holdShift();
        context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
        context.getInput().releaseShift();
        context.waitTicks(BETWEEN_CLICKS);

        context.getInput().pressKey(InputConstants.KEY_1);
        context.waitTicks(BETWEEN_CLICKS);
        context.getInput().pressKey(InputConstants.KEY_F);
        context.waitTicks(BETWEEN_CLICKS);

        moveTo(context, NEXT_PAGE_SLOT);
        context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
        context.waitFor(client -> itemIn(client, 0) == Items.EMERALD, TIMEOUT_TICKS);
        context.takeScreenshot("shop-menu-page-2");

        context.getInput().pressKey(InputConstants.KEY_ESCAPE);
        context.waitForScreen(null);
        context.runOnClient(client -> client.player.connection.sendChat("done"));
    }

    private static Item itemIn(Minecraft client, int slot) {
        return client.player.containerMenu.getSlot(slot).getItem().getItem();
    }

    /** Moves the cursor over a slot of the chest part of the menu, in window pixels. */
    private static void moveTo(ClientGameTestContext context, int slot) {
        double[] at = context.computeOnClient(client -> {
            var window = client.getWindow();
            double x = (window.getGuiScaledWidth() - SCREEN_WIDTH) / 2.0 + 8 + (slot % 9) * 18 + 8;
            double y = (window.getGuiScaledHeight() - SCREEN_HEIGHT) / 2.0 + 18 + (slot / 9) * 18 + 8;
            return new double[] {x * window.getGuiScale(), y * window.getGuiScale()};
        });
        context.getInput().setCursorPos(at[0], at[1]);
        context.waitTick();
    }
}
