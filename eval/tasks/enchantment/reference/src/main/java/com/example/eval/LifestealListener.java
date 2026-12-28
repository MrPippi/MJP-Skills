package com.example.eval;

import org.bukkit.Tag;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.inventory.ItemStack;

/** Heals a player by 1 health point per Lifesteal level on each direct sword hit. */
public final class LifestealListener implements Listener {

    private final Enchantment lifesteal;

    public LifestealListener(Enchantment lifesteal) {
        this.lifesteal = lifesteal;
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onHit(EntityDamageByEntityEvent event) {
        // ENTITY_ATTACK is a direct melee hit; this leaves out sweep, thorns and projectile damage.
        if (event.getCause() != EntityDamageEvent.DamageCause.ENTITY_ATTACK) {
            return;
        }
        if (!(event.getDamager() instanceof Player player)
                || !(event.getEntity() instanceof LivingEntity target)
                || target instanceof ArmorStand) {
            return;
        }
        ItemStack weapon = player.getInventory().getItemInMainHand();
        // Commands and other plugins can force the enchantment onto non-swords.
        if (!Tag.ITEMS_SWORDS.isTagged(weapon.getType())) {
            return;
        }
        int level = weapon.getEnchantmentLevel(lifesteal);
        if (level > 0) {
            player.heal(level); // capped at max health by the server
        }
    }
}
