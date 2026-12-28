package com.example.eval;

import io.papermc.paper.registry.RegistryAccess;
import io.papermc.paper.registry.RegistryKey;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.plugin.java.JavaPlugin;

public final class EvalPlugin extends JavaPlugin {

    @Override
    public void onEnable() {
        Enchantment lifesteal = RegistryAccess.registryAccess()
                .getRegistry(RegistryKey.ENCHANTMENT)
                .getOrThrow(EvalBootstrap.LIFESTEAL);
        getServer().getPluginManager().registerEvents(new LifestealListener(lifesteal), this);
    }
}
