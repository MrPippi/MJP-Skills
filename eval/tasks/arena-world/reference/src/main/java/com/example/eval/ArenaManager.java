package com.example.eval;

import org.bukkit.Difficulty;
import org.bukkit.GameRules;
import org.bukkit.Location;
import org.bukkit.Server;
import org.bukkit.World;
import org.bukkit.WorldCreator;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.logging.Level;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * Creates and destroys arena worlds. Everything runs on the main thread, including file deletion
 * (void arenas are small), so a deletion can never race with the creation of a new arena.
 */
final class ArenaManager {

    private static final Pattern NAME = Pattern.compile("[A-Za-z0-9_-]{1,64}");
    private static final Set<String> RESERVED = Set.of("overworld", "the_nether", "the_end");
    /** Delay before retrying a failed deletion, or re-checking a successful one for late writes. */
    private static final long RECHECK_TICKS = 40L;

    private static final class Arena {
        private final String name;
        private String folder;
        private boolean deleting;

        private Arena(String name, String folder) {
            this.name = name;
            this.folder = folder;
        }
    }

    private final Plugin plugin;
    private final Server server;
    private final ArenaRegistry registry;
    /** Parent of every world's data folder: {@code <main world>/dimensions/minecraft}. */
    private final Path worldRoot;
    private final Map<String, Arena> arenas = new LinkedHashMap<>();

    ArenaManager(Plugin plugin) {
        this.plugin = plugin;
        this.server = plugin.getServer();
        this.registry = new ArenaRegistry(plugin.getDataFolder().toPath().resolve("arenas.txt"));
        this.worldRoot = normalize(server.getWorlds().get(0).getWorldPath()).getParent();
    }

    /** Removes every arena left over from an earlier run. */
    void purgeLeftovers() {
        try {
            registry.load().forEach((name, folder) -> {
                if (NAME.matcher(name).matches() && NAME.matcher(folder).matches()
                        && !RESERVED.contains(folder)) {
                    arenas.put(name, new Arena(name, folder));
                } else {
                    plugin.getLogger().warning("Ignoring invalid arena registry entry: " + name);
                }
            });
        } catch (IOException e) {
            plugin.getLogger().log(Level.SEVERE, "Could not read the arena registry", e);
            return;
        }
        for (Arena arena : List.copyOf(arenas.values())) {
            arena.deleting = true;
            remove(arena);
        }
    }

    World create(String name) {
        requireMainThread();
        if (name == null || !NAME.matcher(name).matches()) {
            throw new IllegalArgumentException("Arena names are 1-64 letters, digits, '_' or '-': " + name);
        }
        String folder = name.toLowerCase(Locale.ROOT);
        if (RESERVED.contains(folder)) {
            throw new IllegalArgumentException("Reserved world name: " + name);
        }

        // A name whose deletion is still pending can be reused once its old data is gone.
        Arena previous = arenas.get(name);
        if (previous != null && previous.deleting) {
            remove(previous);
            if (server.getWorld(name) != null || Files.exists(worldRoot.resolve(previous.folder))) {
                throw new IllegalStateException("The old arena '" + name + "' is not deleted yet");
            }
        }

        // Never adopt an existing world: deleting the "arena" later would destroy it.
        if (server.getWorld(name) != null
                || Files.exists(worldRoot.resolve(folder))
                || arenas.values().stream().anyMatch(a -> !a.deleting && a.folder.equalsIgnoreCase(folder))) {
            throw new IllegalStateException("A world named '" + name + "' already exists");
        }

        Arena arena = new Arena(name, folder);
        arenas.put(name, arena);
        try {
            save(); // before the world exists, so a crash cannot leave an unlisted arena
            World world = new WorldCreator(name)
                    .environment(World.Environment.NORMAL)
                    .generator(new VoidChunkGenerator())
                    .generateStructures(false)
                    .createWorld();
            if (world == null) {
                throw new IllegalStateException("Could not create arena '" + name + "'");
            }
            Path path = normalize(world.getWorldPath());
            if (!worldRoot.equals(path.getParent())) {
                server.unloadWorld(world, false);
                throw new IllegalStateException("Unexpected data folder for arena '" + name + "': " + path);
            }
            arena.folder = path.getFileName().toString();
            save();
            configure(world);
            return world;
        } catch (RuntimeException e) {
            arena.deleting = true;
            remove(arena);
            throw e;
        }
    }

    void delete(String name) {
        requireMainThread();
        Arena arena = arenas.get(name);
        if (arena == null) {
            if (name != null && server.getWorld(name) != null) {
                throw new IllegalArgumentException("Not an arena: " + name);
            }
            return; // already deleted
        }
        if (arena.deleting) {
            return;
        }
        arena.deleting = true;
        if (server.isTickingWorlds()) {
            server.getScheduler().runTask(plugin, () -> remove(arena)); // cannot unload mid-tick
        } else {
            remove(arena);
        }
    }

    /** For onDisable. Anything that cannot be removed now stays registered for the next startup. */
    void shutdown() {
        for (Arena arena : List.copyOf(arenas.values())) {
            arena.deleting = true;
            remove(arena);
        }
    }

    /** Unloads and deletes an arena, and schedules a later check while the plugin is running. */
    private void remove(Arena arena) {
        if (arenas.get(arena.name) != arena) {
            return; // superseded by a newer arena with the same name
        }
        if (unload(arena.name)) {
            deleteData(arena);
        }
        scheduleCheck(arena);
    }

    private void scheduleCheck(Arena arena) {
        if (!plugin.isEnabled()) {
            forgetIfGone(arena);
            return;
        }
        server.getScheduler().runTaskLater(plugin, () -> {
            if (arenas.get(arena.name) != arena) {
                return;
            }
            if (unload(arena.name)) {
                deleteData(arena);
            }
            if (!forgetIfGone(arena)) {
                scheduleCheck(arena);
            }
        }, RECHECK_TICKS);
    }

    private boolean forgetIfGone(Arena arena) {
        if (server.getWorld(arena.name) != null || Files.exists(worldRoot.resolve(arena.folder))) {
            return false;
        }
        arenas.remove(arena.name, arena);
        try {
            save();
        } catch (UncheckedIOException e) {
            plugin.getLogger().log(Level.WARNING, "Could not update the arena registry", e);
        }
        return true;
    }

    /** @return true if no world with this name is loaded any more */
    private boolean unload(String name) {
        World world = server.getWorld(name);
        if (world == null) {
            return true;
        }
        Location exit = server.getWorlds().get(0).getSpawnLocation();
        for (Player player : List.copyOf(world.getPlayers())) {
            if (player.isDead()) {
                player.spigot().respawn();
            }
            player.leaveVehicle();
            player.eject();
            if (player.getWorld().equals(world)) {
                player.teleport(exit);
            }
        }
        boolean unloaded = server.unloadWorld(world, false);
        if (!unloaded) {
            plugin.getLogger().warning("Could not unload arena " + name + " yet");
        }
        return unloaded;
    }

    private void deleteData(Arena arena) {
        Path folder = worldRoot.resolve(arena.folder);
        if (!Files.exists(folder, LinkOption.NOFOLLOW_LINKS)) {
            return;
        }
        try (Stream<Path> paths = Files.walk(folder)) {
            for (Path path : paths.sorted(Comparator.reverseOrder()).toList()) {
                Files.deleteIfExists(path);
            }
        } catch (IOException | UncheckedIOException e) {
            plugin.getLogger().log(Level.WARNING, "Could not delete arena data yet: " + folder, e);
        }
    }

    private void save() {
        Map<String, String> entries = new LinkedHashMap<>();
        arenas.values().forEach(arena -> entries.put(arena.name, arena.folder));
        try {
            registry.save(entries);
        } catch (IOException e) {
            throw new UncheckedIOException("Could not write the arena registry", e);
        }
    }

    private static void configure(World world) {
        world.setAutoSave(false);
        world.setDifficulty(Difficulty.NORMAL);
        world.setGameRule(GameRules.SPAWN_MOBS, false);
        world.setGameRule(GameRules.SPAWN_MONSTERS, false);
        world.setGameRule(GameRules.SPAWN_PHANTOMS, false);
        world.setGameRule(GameRules.SPAWN_PATROLS, false);
        world.setGameRule(GameRules.SPAWN_WANDERING_TRADERS, false);
        world.setGameRule(GameRules.SPAWN_WARDENS, false);
    }

    private void requireMainThread() {
        if (!server.isPrimaryThread()) {
            throw new IllegalStateException("Arenas must be managed on the main thread");
        }
    }

    private static Path normalize(Path path) {
        return path.toAbsolutePath().normalize();
    }
}
