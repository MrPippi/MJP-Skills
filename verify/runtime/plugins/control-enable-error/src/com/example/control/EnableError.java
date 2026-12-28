package com.example.control;

import org.bukkit.plugin.java.JavaPlugin;

/** Negative control: fails in onEnable. The runner must report it although the server keeps running. */
public final class EnableError extends JavaPlugin {

    @Override
    public void onEnable() {
        throw new IllegalStateException("deliberate failure in onEnable");
    }
}
