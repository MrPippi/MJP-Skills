package com.example.eval.store;

import java.util.Objects;

/**
 * Serialized item stacks as they are stored. {@code dataVersion} is the Minecraft data version of the server that wrote them;
 * it is kept next to the bytes so that it can be checked without parsing them.
 */
public record StoredItems(byte[] data, int dataVersion) {

    public StoredItems {
        Objects.requireNonNull(data, "data");
    }
}
