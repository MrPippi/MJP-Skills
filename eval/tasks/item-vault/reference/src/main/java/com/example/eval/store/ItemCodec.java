package com.example.eval.store;

import org.bukkit.Bukkit;
import org.bukkit.inventory.ItemStack;

/**
 * Item stacks to bytes and back with Paper's own format: the complete item with all of its components, plus the data version,
 * so items written by an older server are upgraded while reading. Slots are kept.
 */
public final class ItemCodec {

    private ItemCodec() {
    }

    /** Null and empty stacks are allowed. Main thread: the array usually belongs to a live inventory. */
    public static StoredItems encode(ItemStack[] contents) {
        return new StoredItems(ItemStack.serializeItemsAsBytes(contents), currentDataVersion());
    }

    /** One entry per stored slot; empty slots are {@link ItemStack#empty()}, never null. */
    public static ItemStack[] decode(StoredItems stored) throws ItemDataException {
        if (stored.dataVersion() > currentDataVersion()) {
            throw new ItemDataException("Items were saved by a newer Minecraft version (data version " + stored.dataVersion()
                    + ", this server has " + currentDataVersion() + ")");
        }
        try {
            return ItemStack.deserializeItemsFromBytes(stored.data());
        } catch (RuntimeException e) {
            // damaged bytes, or an item that no longer exists (a removed data pack enchantment, for example)
            throw new ItemDataException("Stored items cannot be read", e);
        }
    }

    @SuppressWarnings("deprecation") // UnsafeValues is not stable API, but there is no other way to ask for this number
    private static int currentDataVersion() {
        return Bukkit.getUnsafe().getDataVersion();
    }
}
