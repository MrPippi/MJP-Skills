package com.example.eval.store;

import org.slf4j.Logger;

import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

/**
 * Runs every read and write on one thread, so a load that follows a save always sees it. Items that could not be written stay in
 * memory, are used by later loads and are tried again.
 */
public final class VaultSaver {

    private final VaultStore store;
    private final Logger logger;
    private final Map<UUID, StoredItems> unsaved = new ConcurrentHashMap<>();
    private final ExecutorService thread = Executors.newSingleThreadExecutor(task -> {
        Thread t = new Thread(task, "Vault-storage");
        t.setDaemon(true);
        return t;
    });

    public VaultSaver(VaultStore store, Logger logger) {
        this.store = store;
        this.logger = logger;
    }

    public CompletableFuture<Optional<StoredItems>> load(UUID id) {
        return CompletableFuture.supplyAsync(() -> {
            StoredItems newer = unsaved.get(id);
            return newer != null ? Optional.of(newer) : store.load(id);
        }, thread);
    }

    public void save(UUID id, StoredItems items) {
        unsaved.put(id, items);
        thread.execute(() -> write(id));
    }

    /** Call from a repeating task: tries failed writes again. */
    public void retryFailed() {
        if (!unsaved.isEmpty()) {
            thread.execute(this::writeAll);
        }
    }

    /** Waits for the queue, writes what is left on the calling thread, then closes the store. */
    public void close(long timeoutSeconds) {
        thread.shutdown();
        try {
            if (!thread.awaitTermination(timeoutSeconds, TimeUnit.SECONDS)) {
                logger.error("Vault storage is still busy after {} s; {} vault(s) may not be saved", timeoutSeconds, unsaved.size());
                return; // the thread still uses the connection: do not close it underneath
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        writeAll();
        if (!unsaved.isEmpty()) {
            logger.error("Vaults not saved: {}", unsaved.keySet());
        }
        store.close();
    }

    private void writeAll() {
        unsaved.keySet().forEach(this::write);
    }

    private void write(UUID id) {
        StoredItems items = unsaved.get(id);
        if (items == null) {
            return; // a newer save was written already
        }
        try {
            store.save(id, items);
            unsaved.remove(id, items); // not if a newer one arrived meanwhile
        } catch (RuntimeException e) {
            logger.error("Failed to save vault {}; keeping it in memory and trying again", id, e);
        }
    }
}
