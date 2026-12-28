package com.example.eval;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.channels.Channels;
import java.nio.channels.FileChannel;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Stores all balances in one file. A save writes a temporary file, forces it to disk and then
 * atomically renames it over the old one, so the file is always either the old or the new state,
 * even if the process is killed during the save.
 */
final class BalanceFile {

    private static final int MAGIC = 0x45434F31; // "ECO1"

    private final Path file;
    private final Path temporary;

    BalanceFile(Path file) {
        this.file = file;
        this.temporary = file.resolveSibling(file.getFileName() + ".tmp");
    }

    /** An absent file means no balances yet. A damaged file is an error and is left untouched. */
    Map<UUID, Long> load() throws IOException {
        Map<UUID, Long> balances = new HashMap<>();
        try (DataInputStream in = new DataInputStream(new BufferedInputStream(Files.newInputStream(file)))) {
            if (in.readInt() != MAGIC) {
                throw new IOException("Not a balance file: " + file);
            }
            int count = in.readInt();
            for (int i = 0; i < count; i++) {
                UUID player = new UUID(in.readLong(), in.readLong());
                long balance = in.readLong();
                if (balance <= 0 || balances.put(player, balance) != null) {
                    throw new IOException("Invalid entry in balance file: " + file);
                }
            }
            if (count < 0 || in.read() != -1) {
                throw new IOException("Unexpected length of balance file: " + file);
            }
        } catch (NoSuchFileException e) {
            return balances;
        }
        return balances;
    }

    void save(Map<UUID, Long> balances) throws IOException {
        Files.createDirectories(file.toAbsolutePath().getParent());
        try (FileChannel channel = FileChannel.open(temporary, StandardOpenOption.CREATE,
                StandardOpenOption.WRITE, StandardOpenOption.TRUNCATE_EXISTING)) {
            DataOutputStream out = new DataOutputStream(
                    new BufferedOutputStream(Channels.newOutputStream(channel)));
            out.writeInt(MAGIC);
            out.writeInt(balances.size());
            for (Map.Entry<UUID, Long> entry : balances.entrySet()) {
                out.writeLong(entry.getKey().getMostSignificantBits());
                out.writeLong(entry.getKey().getLeastSignificantBits());
                out.writeLong(entry.getValue());
            }
            out.flush();
            channel.force(true);
        }
        Files.move(temporary, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
    }
}
