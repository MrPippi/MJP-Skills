package com.example.eval.store;

/** Stored items could not be read. Checked on purpose: the caller must not continue with an empty inventory and save over the data. */
public final class ItemDataException extends Exception {

    public ItemDataException(String message) {
        super(message);
    }

    public ItemDataException(String message, Throwable cause) {
        super(message, cause);
    }
}
