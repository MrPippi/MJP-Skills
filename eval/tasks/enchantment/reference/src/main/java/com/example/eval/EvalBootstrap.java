package com.example.eval;

import io.papermc.paper.plugin.bootstrap.BootstrapContext;
import io.papermc.paper.plugin.bootstrap.PluginBootstrap;
import io.papermc.paper.plugin.lifecycle.event.types.LifecycleEvents;
import io.papermc.paper.registry.RegistryKey;
import io.papermc.paper.registry.TypedKey;
import io.papermc.paper.registry.data.EnchantmentRegistryEntry;
import io.papermc.paper.registry.event.RegistryEvents;
import io.papermc.paper.registry.keys.EnchantmentKeys;
import io.papermc.paper.registry.keys.tags.EnchantmentTagKeys;
import io.papermc.paper.registry.keys.tags.ItemTypeTagKeys;
import io.papermc.paper.registry.set.RegistrySet;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.inventory.EquipmentSlotGroup;

import java.util.Set;

/** Registers the Lifesteal enchantment before the registries freeze. */
public final class EvalBootstrap implements PluginBootstrap {

    static final TypedKey<Enchantment> LIFESTEAL =
            EnchantmentKeys.create(Key.key("evalplugin", "lifesteal"));

    @Override
    public void bootstrap(BootstrapContext context) {
        context.getLifecycleManager().registerEventHandler(RegistryEvents.ENCHANTMENT.compose().newHandler(
                event -> event.registry().register(LIFESTEAL, builder -> builder
                        .description(Component.text("Lifesteal"))
                        .supportedItems(event.getOrCreateTag(ItemTypeTagKeys.SWORDS))
                        .primaryItems(event.getOrCreateTag(ItemTypeTagKeys.SWORDS))
                        .weight(5)
                        .maxLevel(3)
                        .minimumCost(EnchantmentRegistryEntry.EnchantmentCost.of(5, 9))
                        .maximumCost(EnchantmentRegistryEntry.EnchantmentCost.of(55, 9))
                        .anvilCost(4)
                        .activeSlots(EquipmentSlotGroup.MAINHAND)
                        .exclusiveWith(RegistrySet.keySet(RegistryKey.ENCHANTMENT, EnchantmentKeys.SMITE)))));

        // Membership in this tag is what makes the enchanting table offer it.
        context.getLifecycleManager().registerEventHandler(
                LifecycleEvents.TAGS.postFlatten(RegistryKey.ENCHANTMENT),
                event -> event.registrar().addToTag(EnchantmentTagKeys.IN_ENCHANTING_TABLE, Set.of(LIFESTEAL)));
    }
}
