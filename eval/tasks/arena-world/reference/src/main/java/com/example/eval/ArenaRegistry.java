package com.example.eval;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * On-disk list of arenas that may still have data, one {@code name<TAB>folder} line each.
 * An entry is written before its world is created and removed only after its data is gone.
 */
final class ArenaRegistry {

    private final Path file;

    ArenaRegistry(Path file) {
        this.file = file;
    }

    /** @return arena name to data folder name */
    Map<String, String> load() throws IOException {
        Map<String, String> entries = new LinkedHashMap<>();
        if (Files.exists(file)) {
            for (String line : Files.readAllLines(file, StandardCharsets.UTF_8)) {
                String[] parts = line.split("\t");
                if (parts.length == 2) {
                    entries.put(parts[0], parts[1]);
                }
            }
        }
        return entries;
    }

    /** Replaces the file in one atomic step, so a crash never leaves a partial list. */
    void save(Map<String, String> entries) throws IOException {
        StringBuilder text = new StringBuilder();
        entries.forEach((name, folder) -> text.append(name).append('\t').append(folder).append('\n'));

        Files.createDirectories(file.getParent());
        Path temporary = file.resolveSibling(file.getFileName() + ".tmp");
        try (FileChannel channel = FileChannel.open(temporary, StandardOpenOption.CREATE,
                StandardOpenOption.WRITE, StandardOpenOption.TRUNCATE_EXISTING)) {
            ByteBuffer buffer = StandardCharsets.UTF_8.encode(text.toString());
            while (buffer.hasRemaining()) {
                channel.write(buffer);
            }
            channel.force(true);
        }
        Files.move(temporary, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
    }
}
