package com.example.eval;

import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetActionBarTextPacket;
import net.minecraft.server.level.ServerPlayer;
import org.bukkit.craftbukkit.entity.CraftPlayer;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

public final class EvalPlugin extends JavaPlugin {

    /**
     * Sends {@code text} to the player's action bar with the vanilla packet.
     * The text is used literally: it is not parsed as JSON or as a translation key.
     */
    public void sendActionBar(Player player, String text) {
        ServerPlayer handle = ((CraftPlayer) player).getHandle();
        handle.connection.send(new ClientboundSetActionBarTextPacket(Component.literal(text)));
    }
}
