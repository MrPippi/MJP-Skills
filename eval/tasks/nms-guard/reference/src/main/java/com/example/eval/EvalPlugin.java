package com.example.eval;

import org.bukkit.Location;
import org.bukkit.entity.LivingEntity;
import org.bukkit.plugin.java.JavaPlugin;

public final class EvalPlugin extends JavaPlugin {

    private GuardManager guards;

    @Override
    public void onEnable() {
        guards = new GuardManager(this);
        getServer().getPluginManager().registerEvents(guards, this);
        // Chunks that are already loaded (spawn area, /reload) will not fire EntitiesLoadEvent again.
        guards.restoreAll();
    }

    /**
     * Spawns a guard. Main thread only.
     *
     * @return the guard, or null if another plugin cancelled the spawn
     */
    public LivingEntity spawnGuard(Location location) {
        return guards.spawn(location);
    }
}
