package com.example.client;

import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.Minecraft;

import java.util.function.Predicate;

/** Talks to the ClientProbe on the server (verify/runtime/support/real-client), which judges the scenario. */
final class Chat {

    private Chat() {
    }

    /** Asks the server to open a page. */
    static void open(ClientGameTestContext context, String page) {
        say(context, "open " + page);
    }

    /** Reports something only the client knows; the server counts it as a check. */
    static void saw(ClientGameTestContext context, String what, boolean value) {
        say(context, "saw " + value + " " + what);
    }

    /** Reports whether {@code expected} comes true within {@code ticks}, without failing the client when it does not. */
    static void sees(ClientGameTestContext context, String what, Predicate<Minecraft> expected, int ticks) {
        boolean seen = context.computeOnClient(expected::test);
        for (int tick = 0; tick < ticks && !seen; tick++) {
            context.waitTick();
            seen = context.computeOnClient(expected::test);
        }
        saw(context, what, seen);
    }

    static void done(ClientGameTestContext context) {
        say(context, "done");
    }

    private static void say(ClientGameTestContext context, String message) {
        context.runOnClient(client -> client.player.connection.sendChat(message));
        context.waitTicks(2);
    }
}
