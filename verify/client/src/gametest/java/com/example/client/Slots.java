package com.example.client;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.MouseHandler;
import net.minecraft.client.input.MouseButtonInfo;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

import java.lang.reflect.Method;

/** Moves the real mouse over the slots of a container screen and clicks them. */
record Slots(int width, int height) {

    /** Longer than a menu's click debounce, plus the round trip to the server. */
    static final int BETWEEN_CLICKS = 10;

    /** A chest screen with this many rows. */
    static Slots chest(int rows) {
        return new Slots(176, 114 + rows * 18);
    }

    static ItemStack item(Minecraft client, int slot) {
        return client.player.containerMenu.getSlot(slot).getItem();
    }

    /** Moves the cursor to the middle of a slot of the open menu. */
    void moveTo(ClientGameTestContext context, int slot) {
        int[] at = context.computeOnClient(client -> {
            Slot target = client.player.containerMenu.getSlot(slot);
            return new int[] {target.x + 8, target.y + 8};
        });
        moveTo(context, at[0], at[1]);
    }

    /** Moves the cursor to a position inside the screen's picture, in GUI pixels. */
    void moveTo(ClientGameTestContext context, int x, int y) {
        double[] at = context.computeOnClient(client -> {
            var window = client.getWindow();
            int left = (window.getGuiScaledWidth() - width) / 2;
            int top = (window.getGuiScaledHeight() - height) / 2;
            return new double[] {(left + x) * window.getGuiScale(), (top + y) * window.getGuiScale()};
        });
        context.getInput().setCursorPos(at[0], at[1]);
        context.waitTick();
    }

    void click(ClientGameTestContext context, int slot) {
        moveTo(context, slot);
        context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
        context.waitTicks(BETWEEN_CLICKS);
    }

    void shiftClick(ClientGameTestContext context, int slot) {
        moveTo(context, slot);
        context.runOnClient(client -> {
            shiftMouse(client, InputConstants.PRESS);
            shiftMouse(client, InputConstants.RELEASE);
        });
        context.waitTicks(BETWEEN_CLICKS);
    }

    /**
     * A left mouse event with Shift held. TestInput cannot do this: it sends every mouse event without modifier keys,
     * so holdShift() followed by pressMouse() arrives as a plain click.
     */
    private static void shiftMouse(Minecraft client, int action) {
        try {
            Method onButton = MouseHandler.class.getDeclaredMethod("onButton", long.class, MouseButtonInfo.class, int.class);
            onButton.setAccessible(true);
            onButton.invoke(client.mouseHandler, client.getWindow().handle(),
                    new MouseButtonInfo(InputConstants.MOUSE_BUTTON_LEFT, InputConstants.MOD_SHIFT), action);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("MouseHandler#onButton changed in this Minecraft version", e);
        }
    }

    /** Every way to take the item of a slot: left click, shift-click, number key 1, swap to the off hand. */
    void tryToTake(ClientGameTestContext context, int slot) {
        click(context, slot);
        shiftClick(context, slot);
        context.getInput().pressKey(InputConstants.KEY_1);
        context.waitTicks(BETWEEN_CLICKS);
        context.getInput().pressKey(InputConstants.KEY_F);
        context.waitTicks(BETWEEN_CLICKS);
    }

    /** Holds the left button while moving over the slots, which spreads the carried stack over them. */
    void drag(ClientGameTestContext context, int... slots) {
        moveTo(context, slots[0]);
        context.getInput().holdMouse(InputConstants.MOUSE_BUTTON_LEFT);
        context.waitTick();
        for (int slot : slots) {
            moveTo(context, slot);
        }
        context.getInput().releaseMouse(InputConstants.MOUSE_BUTTON_LEFT);
        context.waitTicks(BETWEEN_CLICKS);
    }

    static void close(ClientGameTestContext context) {
        context.getInput().pressKey(InputConstants.KEY_ESCAPE);
        context.waitForScreen(null);
        context.waitTicks(BETWEEN_CLICKS);
    }
}
