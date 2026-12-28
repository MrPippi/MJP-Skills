package com.example.eval;

import com.destroystokyo.paper.event.entity.EntityAddToWorldEvent;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.TagValueOutput;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.craftbukkit.CraftWorld;
import org.bukkit.craftbukkit.entity.CraftEntity;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Zombie;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.CreatureSpawnEvent;
import org.bukkit.event.entity.EntityCombustByBlockEvent;
import org.bukkit.event.entity.EntityCombustByEntityEvent;
import org.bukkit.event.entity.EntityCombustEvent;
import org.bukkit.event.world.EntitiesLoadEvent;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;

import java.util.List;

/**
 * Spawns guards and keeps them guards. A guard is saved as an ordinary zombie carrying a marker, so whenever the
 * server recreates one from its data (chunk load, restart, change of world) it is swapped for a {@link GuardZombie}.
 */
@SuppressWarnings("UnstableApiUsage")
final class GuardManager implements Listener {

    private final Plugin plugin;
    private final NamespacedKey guardKey;

    GuardManager(Plugin plugin) {
        this.plugin = plugin;
        this.guardKey = new NamespacedKey(plugin, "guard");
    }

    LivingEntity spawn(Location location) {
        ServerLevel level = ((CraftWorld) location.getWorld()).getHandle();
        GuardZombie guard = new GuardZombie(level);
        guard.snapTo(location.getX(), location.getY(), location.getZ(), location.getYaw(), location.getPitch());
        LivingEntity bukkitGuard = (LivingEntity) guard.getBukkitEntity();
        bukkitGuard.getPersistentDataContainer().set(guardKey, PersistentDataType.BOOLEAN, true);
        return level.addFreshEntity(guard, CreatureSpawnEvent.SpawnReason.CUSTOM) ? bukkitGuard : null;
    }

    void restoreAll() {
        for (World world : plugin.getServer().getWorlds()) {
            world.getEntitiesByClass(Zombie.class).forEach(this::restore);
        }
    }

    @EventHandler
    public void onEntitiesLoad(EntitiesLoadEvent event) {
        event.getEntities().forEach(this::restore);
    }

    /** Covers recreation without a chunk load, such as going through a portal. */
    @EventHandler
    public void onAddToWorld(EntityAddToWorldEvent event) {
        Entity entity = event.getEntity();
        if (needsRestore(entity)) {
            // The world must not be modified while the entity is still being added.
            plugin.getServer().getScheduler().runTask(plugin, () -> restore(entity));
        }
    }

    /** Stops daylight burning. Fire from blocks (fire, lava) and from attackers still applies. */
    @EventHandler(ignoreCancelled = true)
    public void onCombust(EntityCombustEvent event) {
        if (event instanceof EntityCombustByBlockEvent || event instanceof EntityCombustByEntityEvent) {
            return;
        }
        if (isGuard(event.getEntity())) {
            event.setCancelled(true);
        }
    }

    private boolean isGuard(Entity entity) {
        return entity.getPersistentDataContainer().has(guardKey, PersistentDataType.BOOLEAN);
    }

    private boolean needsRestore(Entity entity) {
        return isGuard(entity) && !(((CraftEntity) entity).getHandle() instanceof GuardZombie);
    }

    private void restore(Entity entity) {
        if (!entity.isValid() || !needsRestore(entity)) {
            return;
        }
        net.minecraft.world.entity.Entity old = ((CraftEntity) entity).getHandle();
        ServerLevel level = ((CraftWorld) entity.getWorld()).getHandle();

        TagValueOutput output = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, old.registryAccess());
        old.saveWithoutId(output);
        CompoundTag data = output.buildResult();

        GuardZombie guard = new GuardZombie(level);
        guard.load(TagValueInput.create(ProblemReporter.DISCARDING, old.registryAccess(), data));

        Entity vehicle = entity.getVehicle();
        List<Entity> passengers = entity.getPassengers();
        entity.remove(); // first, because both have the same UUID
        level.addFreshEntity(guard, null); // null: this is not a new spawn

        Entity replacement = guard.getBukkitEntity();
        if (vehicle != null) {
            vehicle.addPassenger(replacement);
        }
        passengers.forEach(replacement::addPassenger);
    }
}
