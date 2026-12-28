package com.example.eval.store;

import java.util.Optional;
import java.util.UUID;

/** Blocking persistence, used by one thread at a time (see {@link VaultSaver}). Throws unchecked exceptions on failure. */
public interface VaultStore extends AutoCloseable {

    Optional<StoredItems> load(UUID id);

    /** Inserts or replaces. */
    void save(UUID id, StoredItems items);

    @Override
    void close();
}
