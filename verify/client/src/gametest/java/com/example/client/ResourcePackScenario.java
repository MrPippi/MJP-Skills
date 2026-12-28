package com.example.client;

import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.server.packs.repository.PackSource;

/** Joins with the pack of paper-resource-pack, gets an update in game and is kicked when a pack cannot be loaded. */
final class ResourcePackScenario {

    private static final int RELOAD_TICKS = 30 * 20;
    /** The probe's pack renames this block; the number is the version of the pack. */
    private static final String RENAMED = "block.minecraft.dirt";

    private ResourcePackScenario() {
    }

    static void play(ClientGameTestContext context, boolean prompted) {
        boolean applied = context.computeOnClient(client -> I18n.get(RENAMED).equals("Packed Dirt 1"));
        Chat.saw(context, "the prompt shows the message of the config", prompted);
        Chat.saw(context, "the pack is applied when the player joins", applied);

        Chat.open(context, "update");
        Chat.sees(context, "an updated pack is applied in game", client -> I18n.get(RENAMED).equals("Packed Dirt 2"), RELOAD_TICKS);
        Chat.saw(context, "the update replaces the old pack", context.computeOnClient(ResourcePackScenario::serverPacks) == 1L);

        // The server sends a pack that does not match its hash, and must disconnect the player for it
        Chat.open(context, "broken");
    }

    private static long serverPacks(Minecraft client) {
        return client.getResourcePackRepository().getSelectedPacks().stream()
                .filter(pack -> pack.getPackSource() == PackSource.SERVER).count();
    }
}
