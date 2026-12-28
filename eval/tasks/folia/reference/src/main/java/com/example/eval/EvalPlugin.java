package com.example.eval;

import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.concurrent.atomic.AtomicInteger;

/**
 * Heals every hurt online player every 5 seconds. Uses the Paper schedulers that Folia shares:
 * the global region scheduler drives the rounds, and each player is healed on their own entity scheduler.
 */
public final class EvalPlugin extends JavaPlugin {

    private static final long PERIOD_TICKS = 5 * 20L;
    private static final double HEAL_AMOUNT = 2.0;

    private final AtomicInteger healRounds = new AtomicInteger();

    @Override
    public void onEnable() {
        healRounds.set(0);
        getServer().getGlobalRegionScheduler()
                .runAtFixedRate(this, task -> runHealRound(), PERIOD_TICKS, PERIOD_TICKS);
    }

    @Override
    public void onDisable() {
        getServer().getGlobalRegionScheduler().cancelTasks(this);
    }

    /** Number of healing rounds run since the plugin was enabled. */
    public int healRounds() {
        return healRounds.get();
    }

    private void runHealRound() {
        healRounds.incrementAndGet();
        for (Player player : getServer().getOnlinePlayers()) {
            // On Folia a player may only be read or changed on the thread of the region they are in.
            player.getScheduler().run(this, task -> heal(player), null);
        }
    }

    private void heal(Player player) {
        if (player.isDead()) {
            return;
        }
        AttributeInstance maxHealth = player.getAttribute(Attribute.MAX_HEALTH);
        if (maxHealth != null && player.getHealth() < maxHealth.getValue()) {
            // heal() caps at maximum health and fires EntityRegainHealthEvent, so other plugins can react.
            player.heal(HEAL_AMOUNT);
        }
    }
}
