package com.example.eval;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Thread-safe in-memory balances. Every operation, including the snapshot taken for saving,
 * runs under the same lock, so a snapshot can never contain half of a transfer.
 * No disk I/O happens here.
 */
final class Ledger {

    /** Only positive balances are stored; a missing player has 0. */
    private final Map<UUID, Long> balances;
    private boolean dirty;
    private boolean closed;

    Ledger(Map<UUID, Long> initial) {
        this.balances = new HashMap<>(initial);
    }

    synchronized long balance(UUID player) {
        return player == null ? 0L : balances.getOrDefault(player, 0L);
    }

    synchronized boolean deposit(UUID player, long amount) {
        if (closed || player == null || amount <= 0) {
            return false;
        }
        long current = balances.getOrDefault(player, 0L);
        if (amount > Long.MAX_VALUE - current) {
            return false;
        }
        set(player, current + amount);
        return true;
    }

    synchronized boolean withdraw(UUID player, long amount) {
        if (closed || player == null || amount <= 0) {
            return false;
        }
        long current = balances.getOrDefault(player, 0L);
        if (amount > current) {
            return false;
        }
        set(player, current - amount);
        return true;
    }

    synchronized boolean transfer(UUID from, UUID to, long amount) {
        if (closed || from == null || to == null || from.equals(to) || amount <= 0) {
            return false;
        }
        long source = balances.getOrDefault(from, 0L);
        long target = balances.getOrDefault(to, 0L);
        if (amount > source || amount > Long.MAX_VALUE - target) {
            return false;
        }
        set(from, source - amount);
        set(to, target + amount);
        return true;
    }

    /** Returns a copy of all balances if anything changed since the last call, otherwise null. */
    synchronized Map<UUID, Long> takeSnapshotIfDirty() {
        if (!dirty) {
            return null;
        }
        Map<UUID, Long> copy = new HashMap<>(balances);
        dirty = false;
        return copy;
    }

    /** Called when a snapshot could not be written, so that it is retried. */
    synchronized void markDirty() {
        dirty = true;
    }

    /** Rejects all further changes; balances stay readable. */
    synchronized void close() {
        closed = true;
    }

    private void set(UUID player, long value) {
        if (value == 0) {
            balances.remove(player);
        } else {
            balances.put(player, value);
        }
        dirty = true;
    }
}
