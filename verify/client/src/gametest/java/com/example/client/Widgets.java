package com.example.client;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.AbstractStringWidget;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.events.ContainerEventHandler;
import net.minecraft.client.gui.components.events.GuiEventListener;

import java.util.Optional;

/** Finds buttons and fields of the open screen by the start of their label and clicks them with the real mouse. */
final class Widgets {

    private static final int TIMEOUT_TICKS = 20 * 20;

    private Widgets() {
    }

    /** Clicks the middle of the widget. */
    static void click(ClientGameTestContext context, String label) {
        click(context, label, 0.5);
    }

    /** Clicks the widget at {@code across} of its width: 0 is the left edge, 1 the right edge. */
    static void click(ClientGameTestContext context, String label, double across) {
        context.waitFor(client -> find(client, label).isPresent(), TIMEOUT_TICKS);
        double[] at = context.computeOnClient(client -> {
            AbstractWidget widget = find(client, label).orElseThrow();
            double scale = client.getWindow().getGuiScale();
            double x = widget.getX() + 1 + across * (widget.getWidth() - 2);
            return new double[] {x * scale, (widget.getY() + widget.getHeight() / 2.0) * scale};
        });
        context.getInput().setCursorPos(at[0], at[1]);
        context.waitTick();
        context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
        context.waitTick();
    }

    static Optional<AbstractWidget> find(Minecraft client, String label) {
        return client.gui.screen() == null ? Optional.empty() : find(client.gui.screen(), label);
    }

    private static Optional<AbstractWidget> find(ContainerEventHandler parent, String label) {
        for (GuiEventListener child : parent.children()) {
            // Plain text is skipped: a text field has its label above it, with the same message
            if (child instanceof AbstractWidget widget && !(child instanceof AbstractStringWidget)
                    && widget.getMessage().getString().startsWith(label)) {
                return Optional.of(widget);
            }
            if (child instanceof ContainerEventHandler container) {
                Optional<AbstractWidget> inside = find(container, label);
                if (inside.isPresent()) {
                    return inside;
                }
            }
        }
        return Optional.empty();
    }
}
