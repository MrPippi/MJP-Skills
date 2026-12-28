package com.example.eval;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.logging.Level;
import org.bukkit.plugin.java.JavaPlugin;

/**
 * Persistent whole-coin economy. The public economy methods may be called from any thread.
 * Changes are applied in memory at once and written to disk by a background thread every second.
 */
public class EvalPlugin extends JavaPlugin {

    private static final long SAVE_INTERVAL_MILLIS = 1000;

    private volatile Ledger ledger;
    private BalanceFile balanceFile;
    private ScheduledExecutorService saver;

    @Override
    public void onEnable() {
        balanceFile = new BalanceFile(getDataFolder().toPath().resolve("balances.dat"));
        try {
            ledger = new Ledger(balanceFile.load());
        } catch (IOException e) {
            // Fail to enable rather than start empty and overwrite the existing balances.
            throw new UncheckedIOException("Could not load balances", e);
        }
        // An own thread, not the Bukkit scheduler, so saving does not depend on the server ticking.
        saver = Executors.newSingleThreadScheduledExecutor(
                Thread.ofPlatform().name("EvalPlugin-saver").daemon(true).factory());
        saver.scheduleWithFixedDelay(this::save,
                SAVE_INTERVAL_MILLIS, SAVE_INTERVAL_MILLIS, TimeUnit.MILLISECONDS);
    }

    @Override
    public void onDisable() {
        Ledger current = ledger;
        if (current == null) {
            return;
        }
        // Refuse new changes first, so nothing can be accepted after the final save.
        current.close();
        if (saver != null) {
            saver.shutdown();
            try {
                if (!saver.awaitTermination(10, TimeUnit.SECONDS)) {
                    getLogger().warning("The balance saver is still busy");
                }
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }
        save();
    }

    /** Returns the player's coins, 0 for an unknown player. */
    public long balance(UUID player) {
        Ledger current = ledger;
        return current == null ? 0L : current.balance(player);
    }

    /** Adds coins. False if the amount is not positive or the balance would overflow. */
    public boolean deposit(UUID player, long amount) {
        Ledger current = ledger;
        return current != null && current.deposit(player, amount);
    }

    /** Removes coins. False if the amount is not positive or exceeds the balance. */
    public boolean withdraw(UUID player, long amount) {
        Ledger current = ledger;
        return current != null && current.withdraw(player, amount);
    }

    /**
     * Moves coins between two different players. False if the amount is not positive, both
     * players are the same, the sender has too little or the receiver would overflow.
     */
    public boolean transfer(UUID from, UUID to, long amount) {
        Ledger current = ledger;
        return current != null && current.transfer(from, to, amount);
    }

    private synchronized void save() {
        Ledger current = ledger;
        Map<UUID, Long> snapshot = current.takeSnapshotIfDirty();
        if (snapshot == null) {
            return;
        }
        try {
            balanceFile.save(snapshot);
        } catch (Throwable t) {
            // Catching everything keeps the scheduled task alive; the next run retries.
            current.markDirty();
            getLogger().log(Level.SEVERE, "Could not save balances, will retry", t);
        }
    }
}
