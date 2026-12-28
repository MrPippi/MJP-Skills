package com.example.client;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AnvilScreen;
import net.minecraft.client.gui.screens.inventory.MerchantScreen;
import net.minecraft.world.inventory.AnvilMenu;
import net.minecraft.world.inventory.MerchantMenu;

/** Uses the portable anvil and the shared-stock shop of paper-menu-type-gui. */
final class WorkstationScenario {

    private static final int TIMEOUT_TICKS = 20 * 20;
    private static final int ROUND_TRIP = 20;

    private static final Slots ANVIL = new Slots(176, 166);
    /** Fixed in the client: it is not told about a raised limit. */
    private static final int CLIENT_LIMIT = 40;
    private static final int ANVIL_RESULT = 2;
    private static final int ANVIL_HOTBAR = 30;

    private static final Slots MERCHANT = new Slots(276, 166);
    private static final int MERCHANT_RESULT = 2;
    /** The middle of the first offer in the list on the left. */
    private static final int OFFER_X = 49;
    private static final int OFFER_Y = 28;

    private WorkstationScenario() {
    }

    static void play(ClientGameTestContext context) {
        Chat.open(context, "anvil");
        rename(context, "Excalibur");
        Chat.saw(context, "the client still says Too Expensive above the vanilla limit", tooExpensive(context));
        take(context);

        Chat.open(context, "anvil-capped");
        rename(context, "Durendal");
        Chat.saw(context, "the client shows a price capped below 40 levels as a normal price", !tooExpensive(context));
        take(context);

        shop(context);
    }

    /** Renames a sword whose repair cost is above the vanilla limit of 40 levels. */
    private static void rename(ClientGameTestContext context, String name) {
        context.waitForScreen(AnvilScreen.class);
        ANVIL.shiftClick(context, ANVIL_HOTBAR);
        // The field starts with the current name of the item
        int length = context.computeOnClient(client -> Slots.item(client, 0).getHoverName().getString().length());
        for (int i = 0; i < length; i++) {
            context.getInput().pressKey(InputConstants.KEY_BACKSPACE);
        }
        context.getInput().typeChars(name);
        context.waitTicks(ROUND_TRIP);
        context.takeScreenshot("workstations-anvil-" + name);
    }

    /** The rule by which AnvilScreen draws the red text instead of the price. */
    private static boolean tooExpensive(ClientGameTestContext context) {
        return context.computeOnClient(client -> ((AnvilMenu) client.player.containerMenu).getCost() >= CLIENT_LIMIT
                && !client.player.hasInfiniteMaterials());
    }

    private static void take(ClientGameTestContext context) {
        ANVIL.shiftClick(context, ANVIL_RESULT);
        Slots.close(context);
    }

    /** Buys the whole stock with one shift-click; the server then restocks while the screen is open. */
    private static void shop(ClientGameTestContext context) {
        Chat.open(context, "shop");
        context.waitForScreen(MerchantScreen.class);
        context.waitFor(client -> !offers(client).getOffers().isEmpty(), TIMEOUT_TICKS);
        MERCHANT.moveTo(context, OFFER_X, OFFER_Y);
        context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
        context.waitTicks(Slots.BETWEEN_CLICKS);
        context.takeScreenshot("workstations-shop");
        MERCHANT.shiftClick(context, MERCHANT_RESULT);
        Chat.sees(context, "a sold-out offer is crossed out", WorkstationScenario::soldOut, ROUND_TRIP);
        context.takeScreenshot("workstations-shop-sold-out");

        Chat.open(context, "restock");
        Chat.sees(context, "a restock reaches the open screen", client -> !soldOut(client), ROUND_TRIP);
        Slots.close(context);
    }

    private static MerchantMenu offers(Minecraft client) {
        return (MerchantMenu) client.player.containerMenu;
    }

    private static boolean soldOut(Minecraft client) {
        return offers(client).getOffers().getFirst().isOutOfStock();
    }
}
