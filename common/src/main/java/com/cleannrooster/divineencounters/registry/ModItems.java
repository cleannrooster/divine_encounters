package com.cleannrooster.divineencounters.registry;

import com.cleannrooster.divineencounters.DivineEncounters;
import com.cleannrooster.divineencounters.omen.DivineOmens;
import com.cleannrooster.divineencounters.omen.OmenItem;
import com.cleannrooster.divineencounters.platform.PlatformHelper;
import com.cleannrooster.divineencounters.blessing.WarHornItem;
import dev.architectury.registry.registries.DeferredRegister;
import dev.architectury.registry.registries.RegistrySupplier;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.BlockItem;

public final class ModItems {
    public static final DeferredRegister<Item> ITEMS =
            DeferredRegister.create(DivineEncounters.MOD_ID, Registries.ITEM);

    // Spawn-egg construction differs per loader (Fabric SpawnEggItem vs NeoForge DeferredSpawnEggItem),
    // so it goes through @ExpectPlatform.
    public static final RegistrySupplier<Item> VISAGE_OF_WAR_SPAWN_EGG =
            ITEMS.register("visage_of_war_spawn_egg",
                    () -> PlatformHelper.createSpawnEgg(ModEntities.VISAGE_OF_WAR, 0xf2e3b0, 0x8c2f2f));

    public static final RegistrySupplier<Item> VISAGE_OF_MALICE_SPAWN_EGG =
            ITEMS.register("visage_of_malice_spawn_egg",
                    () -> PlatformHelper.createSpawnEgg(ModEntities.VISAGE_OF_MALICE, 0x140d1c, 0x7d3fa0));

    // Omens arm a player rather than spawning anything: the arena appears at the next place the
    // world will accept one. Rare by intent — one is a whole encounter.
    public static final RegistrySupplier<Item> OMEN_OF_WAR =
            ITEMS.register("omen_of_war", () -> new OmenItem(DivineOmens.OMEN_OF_WAR,
                    new Item.Properties().stacksTo(1).rarity(net.minecraft.world.item.Rarity.EPIC)));

    public static final RegistrySupplier<Item> OMEN_OF_MALICE =
            ITEMS.register("omen_of_malice", () -> new OmenItem(DivineOmens.OMEN_OF_MALICE,
                    new Item.Properties().stacksTo(1).rarity(net.minecraft.world.item.Rarity.EPIC)));

    // Vessels generate in the world rather than being crafted; these exist so an arena can be
    // rebuilt or a vessel re-armed in creative, and so the blocks have something to show in a
    // creative tab. Registered here rather than in ModBlocks so the mod has exactly one item
    // register to initialise.
    public static final RegistrySupplier<Item> VESSEL_OF_WAR =
            ITEMS.register("vessel_of_war",
                    () -> new BlockItem(ModBlocks.VESSEL_OF_WAR.get(),
                            new Item.Properties().rarity(net.minecraft.world.item.Rarity.RARE)));

    public static final RegistrySupplier<Item> VESSEL_OF_MALICE =
            ITEMS.register("vessel_of_malice",
                    () -> new BlockItem(ModBlocks.VESSEL_OF_MALICE.get(),
                            new Item.Properties().rarity(net.minecraft.world.item.Rarity.RARE)));

    public static final RegistrySupplier<Item> MALICIOUS_ANTLER_FRAGMENT =
            ITEMS.register("malicious_antler_fragment", () -> new Item(new Item.Properties()));
    public static final RegistrySupplier<Item> REVERENT_PORCELAIN_FRAGMENT =
            ITEMS.register("reverent_porcelain_fragment", () -> new Item(new Item.Properties()));
    public static final RegistrySupplier<Item> MALICIOUS_GLOCKENSPIEL =
            ITEMS.register("malicious_glockenspiel", () -> new BlockItem(
                    ModBlocks.MALICIOUS_GLOCKENSPIEL.get(), new Item.Properties().stacksTo(1)));
    public static final RegistrySupplier<Item> REVERENT_WAR_HORN =
            ITEMS.register("reverent_war_horn", () -> new WarHornItem(
                    new Item.Properties().stacksTo(1).rarity(net.minecraft.world.item.Rarity.RARE)));

    private ModItems() {
    }
}
