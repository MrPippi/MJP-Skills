package com.example.probe.dialog;

import com.example.menu.gui.ConfirmDialog;
import com.example.menu.gui.Dialogs;
import com.example.menu.gui.PreferencesDialog;
import com.example.menu.gui.PreferencesDialog.Preferences;
import com.example.probe.Probe;
import io.papermc.paper.event.player.AsyncChatEvent;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;

import java.util.ArrayList;
import java.util.List;

/**
 * The dialogs of paper-dialog-ui in the hands of a real client (verify/client, scenario dialogs). The client asks for
 * a page in chat ("open form"), uses it with mouse and keyboard, and reports what only a client can see
 * ("saw true the form closes"). What reached the server is checked here.
 */
public final class DialogClientProbe extends Probe implements Listener {

    private static final Preferences BEFORE = new Preferences("", false, 3, "fast");
    private static final Preferences ENTERED = new Preferences("Builder", true, 10, "safe");
    /** Starting the game takes a while, the first time also downloading it; the runner stops waiting later than this. */
    private static final long JOIN_TIMEOUT = 4 * 60 * 20L;

    private final List<Preferences> saved = new ArrayList<>();
    private int confirmed;
    private int spawnCommands;
    private PreferencesDialog form;
    private ConfirmDialog confirm;

    @Override
    protected void start() {
        Dialogs dialogs = new Dialogs(this);
        form = new PreferencesDialog(dialogs);
        confirm = new ConfirmDialog(dialogs);
        getServer().getPluginManager().registerEvents(this, this);
        later(JOIN_TIMEOUT, () -> {
            check("a client joined and finished in time", false);
            finish();
        });
    }

    @EventHandler
    public void onChat(AsyncChatEvent event) {
        String message = PlainTextComponentSerializer.plainText().serialize(event.message());
        later(1L, () -> handle(event.getPlayer(), message));
    }

    private void handle(Player player, String message) {
        String[] words = message.split(" ", 3);
        switch (words[0]) {
            case "open" -> open(player, words[1]);
            case "saw" -> check(words[2], Boolean.parseBoolean(words[1]));
            case "done" -> judge();
            default -> throw new IllegalArgumentException("Unexpected chat message: " + message);
        }
    }

    private void open(Player player, String page) {
        log("open " + page + " (saved " + saved + ", confirmed " + confirmed + ")");
        switch (page) {
            case "form" -> form.open(player, BEFORE, (who, preferences) -> saved.add(preferences));
            case "confirm" -> confirm.open(player, "Delete home", "Delete home <yellow>base</yellow>?", who -> confirmed++);
            case "confirm-again" -> {
                check("Esc on the confirm page confirms nothing", confirmed == 0);
                open(player, "confirm");
            }
            default -> throw new IllegalArgumentException("Unknown page: " + page);
        }
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        spawnCommands++;
        return true;
    }

    private void judge() {
        log("saved " + saved + ", confirmed " + confirmed + ", /spawn " + spawnCommands);
        check("the form is saved once, with everything the player entered", saved.equals(List.of(ENTERED)));
        check("Confirm runs its action once", confirmed == 1);
        check("a button of the pause menu dialog runs its command", spawnCommands == 1);
        finish();
    }
}
