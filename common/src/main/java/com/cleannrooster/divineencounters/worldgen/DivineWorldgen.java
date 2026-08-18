package com.cleannrooster.divineencounters.worldgen;

import com.cleannrooster.divineencounters.DivineEncounters;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.levelgen.structure.Structure;

/// The two things this mod adds to the world, named.
///
/// There is no registration code here, and that is the point: both are jigsaw **structures** declared
/// entirely in data (`worldgen/structure`, `worldgen/structure_set`, `worldgen/template_pool`, plus a
/// biome tag each). A structure declares its own biomes and its own placement, so nothing has to be
/// injected into anything at runtime.
///
/// That both are structures rather than features is a deliberate, load-bearing choice. A feature has
/// no entry in the structure registry, so `/locate structure` cannot find it and neither can the
/// explorer-compass mods, which enumerate that registry — and a boss trigger hidden in a forest that
/// the world will not point at is found by accident or not at all. The dead tree was a procedural
/// feature first; it lost the ability to be located, which cost more than the procedural variety was
/// worth. The variety came back as four template variants plus the jigsaw's own random rotation.
///
/// These keys exist so that the ids the code knows and the ids the data files use are the same
/// strings, checked by `worldgenCheck`.
public final class DivineWorldgen {
    /// The Visage of War's pedestal arena. Rare, and only in flat biomes — see
    /// `tags/worldgen/biome/war_arena_sites.json`.
    public static final ResourceKey<Structure> WAR_ARENA =
            ResourceKey.create(Registries.STRUCTURE, DivineEncounters.id("war_arena"));

    /// A dead tree carrying a Vessel of Malice, in forests. Four variants in one template pool.
    public static final ResourceKey<Structure> DEAD_TREE =
            ResourceKey.create(Registries.STRUCTURE, DivineEncounters.id("dead_tree"));

    private DivineWorldgen() {
    }
}
