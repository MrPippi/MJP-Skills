package com.example.eval.store;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.Optional;
import java.util.UUID;

/** One BLOB per vault. */
public final class SqliteVaultStore implements VaultStore {

    private final Connection connection;

    public SqliteVaultStore(Path file) {
        try {
            Files.createDirectories(file.toAbsolutePath().getParent());
            Class.forName("org.sqlite.JDBC");
            connection = DriverManager.getConnection("jdbc:sqlite:" + file.toAbsolutePath());
            try (Statement statement = connection.createStatement()) {
                statement.execute("PRAGMA journal_mode=WAL");
                statement.execute("PRAGMA busy_timeout=3000");
                statement.execute("""
                        CREATE TABLE IF NOT EXISTS vaults (
                            id           TEXT PRIMARY KEY,
                            contents     BLOB NOT NULL,
                            data_version INTEGER NOT NULL,
                            updated_at   INTEGER NOT NULL
                        )
                        """);
            }
        } catch (IOException | ClassNotFoundException | SQLException e) {
            throw new IllegalStateException("Failed to open " + file, e);
        }
    }

    @Override
    public Optional<StoredItems> load(UUID id) {
        try (PreparedStatement statement = connection.prepareStatement("SELECT contents, data_version FROM vaults WHERE id = ?")) {
            statement.setString(1, id.toString());
            try (ResultSet rows = statement.executeQuery()) {
                return rows.next() ? Optional.of(new StoredItems(rows.getBytes(1), rows.getInt(2))) : Optional.empty();
            }
        } catch (SQLException e) {
            throw new IllegalStateException("Failed to load vault " + id, e);
        }
    }

    @Override
    public void save(UUID id, StoredItems items) {
        String sql = """
                INSERT INTO vaults (id, contents, data_version, updated_at) VALUES (?, ?, ?, ?)
                ON CONFLICT (id) DO UPDATE SET
                    contents = excluded.contents, data_version = excluded.data_version, updated_at = excluded.updated_at
                """;
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, id.toString());
            statement.setBytes(2, items.data());
            statement.setInt(3, items.dataVersion());
            statement.setLong(4, System.currentTimeMillis());
            statement.executeUpdate();
        } catch (SQLException e) {
            throw new IllegalStateException("Failed to save vault " + id, e);
        }
    }

    @Override
    public void close() {
        try {
            connection.close();
        } catch (SQLException e) {
            throw new IllegalStateException("Failed to close the vault database", e);
        }
    }
}
