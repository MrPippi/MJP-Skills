package com.example.probe.dialog;

import com.example.menu.gui.ConfirmDialog;
import com.example.menu.gui.Dialogs;
import com.example.menu.gui.PreferencesDialog;
import com.example.menu.gui.PreferencesDialog.Preferences;
import com.example.probe.player.ClientProbe;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;

/** The dialogs of paper-dialog-ui in the hands of a real client (verify/client, scenario dialogs). */
public final class DialogClientProbe extends ClientProbe {

    private static final Preferences BEFORE = new Preferences("", false, 3, "fast");
    private static final Preferences ENTERED = new Preferences("Builder", true, 10, "safe");

    private final List<Preferences> saved = new ArrayList<>();
    private int confirmed;
    private int spawnCommands;
    private PreferencesDialog form;
    private ConfirmDialog confirm;

    @Override
    protected void prepare() {
        Dialogs dialogs = new Dialogs(this);
        form = new PreferencesDialog(dialogs);
        confirm = new ConfirmDialog(dialogs);
    }

    @Override
    protected void open(Player player, String page) {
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

    @Override
    protected void judge(Player player) {
        log("saved " + saved + ", confirmed " + confirmed + ", /spawn " + spawnCommands);
        check("the form is saved once, with everything the player entered", saved.equals(List.of(ENTERED)));
        check("Confirm runs its action once", confirmed == 1);
        check("a button of the pause menu dialog runs its command", spawnCommands == 1);
    }
}
