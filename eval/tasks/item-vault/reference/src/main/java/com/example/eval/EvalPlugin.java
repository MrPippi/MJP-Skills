package com.example.eval;

import com.example.eval.store.SqliteVaultStore;
import com.example.eval.store.VaultSaver;
import com.mojang.brigadier.arguments.StringArgumentType;
import io.papermc.paper.command.brigadier.Commands;
import io.papermc.paper.plugin.lifecycle.event.types.LifecycleEvents;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.Locale;
import java.util.UUID;

public class EvalPlugin extends JavaPlugin {

    private static final String USE = "evalplugin.vault";
    private static final String OTHERS = "evalplugin.vault.others";
    private static final long AUTOSAVE_TICKS = 20L * 60;
    private static final long CLOSE_TIMEOUT_SECONDS = 10;

    private VaultService vaults;

    @Override
    public void onEnable() {
        VaultSaver saver = new VaultSaver(new SqliteVaultStore(getDataPath().resolve("vaults.db")), getSLF4JLogger());
        vaults = new VaultService(this, saver);
        getServer().getPluginManager().registerEvents(vaults, this);
        getServer().getScheduler().runTaskTimer(this, vaults::saveOpen, AUTOSAVE_TICKS, AUTOSAVE_TICKS);
        registerCommand();
    }

    @Override
    public void onDisable() {
        if (vaults != null) {
            vaults.close(CLOSE_TIMEOUT_SECONDS);
        }
    }

    /** Opens the vault of {@code owner} on the viewer's screen. Main thread only; does not check permissions. */
    public void openVault(Player viewer, UUID owner) {
        vaults.open(viewer, owner);
    }

    private void registerCommand() {
        getLifecycleManager().registerEventHandler(LifecycleEvents.COMMANDS, event -> event.registrar().register(
                Commands.literal("vault")
                        .requires(source -> source.getSender() instanceof Player player && player.hasPermission(USE))
                        .executes(context -> {
                            Player player = (Player) context.getSource().getSender();
                            openVault(player, player.getUniqueId());
                            return 1;
                        })
                        .then(Commands.argument("player", StringArgumentType.word())
                                .requires(source -> source.getSender().hasPermission(OTHERS))
                                .suggests((context, builder) -> {
                                    String typed = builder.getRemaining().toLowerCase(Locale.ROOT);
                                    Bukkit.getOnlinePlayers().stream()
                                            .map(Player::getName)
                                            .filter(name -> name.toLowerCase(Locale.ROOT).startsWith(typed))
                                            .forEach(builder::suggest);
                                    return builder.buildFuture();
                                })
                                .executes(context -> {
                                    Player player = (Player) context.getSource().getSender();
                                    openOther(player, StringArgumentType.getString(context, "player"));
                                    return 1;
                                }))
                        .build(),
                "Open a personal item vault"));
    }

    private void openOther(Player viewer, String name) {
        Player online = Bukkit.getPlayerExact(name);
        if (online != null) {
            openVault(viewer, online.getUniqueId());
            return;
        }
        // cache only: looking up an unknown name would block the server on a web request
        OfflinePlayer cached = Bukkit.getOfflinePlayerIfCached(name);
        if (cached != null) {
            openVault(viewer, cached.getUniqueId());
            return;
        }
        try {
            openVault(viewer, UUID.fromString(name));
        } catch (IllegalArgumentException e) {
            viewer.sendMessage(Component.text("Unknown player: " + name, NamedTextColor.RED));
        }
    }
}
