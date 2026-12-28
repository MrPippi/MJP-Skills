package com.example.probe.player;

import com.example.probe.Probe;
import io.papermc.paper.event.player.AsyncChatEvent;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;

import java.util.ArrayList;
import java.util.List;

/**
 * Base class of the probes for scenarios with a real Minecraft client (`client` in scenarios.json, verify/client).
 * The client drives the scenario through chat:
 *
 *   open <page>         {@link #open} opens that page for the player
 *   saw <true|false> <what>   a check on something only the client knows, such as the open screen
 *   done                {@link #judge} checks what reached the server, then the server stops
 */
public abstract class ClientProbe extends Probe implements Listener {

    /** Starting the game takes a while, the first time also downloading it; the runner stops waiting later than this. */
    private static final long JOIN_TIMEOUT = 4 * 60 * 20L;

    @Override
    protected final void start() {
        prepare();
        getServer().getPluginManager().registerEvents(this, this);
        later(JOIN_TIMEOUT, () -> {
            check("a client joined and finished in time", false);
            finish();
        });
    }

    /** How the client's clicks in container screens arrived, so that a scenario cannot pass with the wrong input. */
    protected final List<ClickType> clickTypes = new ArrayList<>();

    /** Runs once before a player can ask for anything. */
    protected void prepare() {
    }

    protected abstract void open(Player player, String page);

    protected abstract void judge(Player player);

    @EventHandler
    public final void onChat(AsyncChatEvent event) {
        String message = PlainTextComponentSerializer.plainText().serialize(event.message());
        later(1L, () -> handle(event.getPlayer(), message));
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public final void onAnyClick(InventoryClickEvent event) {
        clickTypes.add(event.getClick());
    }

    private void handle(Player player, String message) {
        String[] words = message.split(" ", 3);
        switch (words[0]) {
            case "open" -> open(player, words[1]);
            case "saw" -> check(words[2], Boolean.parseBoolean(words[1]));
            case "done" -> {
                judge(player);
                finish();
            }
            default -> throw new IllegalArgumentException("Unexpected chat message: " + message);
        }
    }
}
