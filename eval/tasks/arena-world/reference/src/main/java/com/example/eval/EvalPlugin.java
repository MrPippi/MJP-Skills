package com.example.eval;

import org.bukkit.World;
import org.bukkit.plugin.java.JavaPlugin;

public final class EvalPlugin extends JavaPlugin {

    private ArenaManager arenas;

    @Override
    public void onEnable() {
        arenas = new ArenaManager(this);
        arenas.purgeLeftovers();
    }

    @Override
    public void onDisable() {
        if (arenas != null) {
            arenas.shutdown();
        }
    }

    /** Creates and loads a new empty void world. Main thread only. */
    public World createArena(String name) {
        return arenas.create(name);
    }

    /** Unloads an arena and permanently deletes its data; may finish a little later. Main thread only. */
    public void deleteArena(String name) {
        arenas.delete(name);
    }
}
