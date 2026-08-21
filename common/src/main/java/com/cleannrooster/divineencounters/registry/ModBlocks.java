package com.cleannrooster.divineencounters.registry;

import com.cleannrooster.divineencounters.DivineEncounters;
import com.cleannrooster.divineencounters.encounter.vessel.DivineVessels;
import com.cleannrooster.divineencounters.encounter.vessel.SummoningVesselBlock;
import com.cleannrooster.divineencounters.encounter.vessel.VesselSummon;
import com.cleannrooster.divineencounters.blessing.MaliciousGlockenspielBlock;
import dev.architectury.registry.registries.DeferredRegister;
import dev.architectury.registry.registries.RegistrySupplier;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import org.jetbrains.annotations.Nullable;

import java.util.List;

public final class ModBlocks {
    public static final DeferredRegister<Block> BLOCKS =
            DeferredRegister.create(DivineEncounters.MOD_ID, Registries.BLOCK);

    /// Placed by worldgen at the centre of the pedestal arena. See
    /// {@code tools/gen_war_arena.py} — the template contains this block by name, so a rename here
    /// silently empties the arena.
    public static final RegistrySupplier<Block> VESSEL_OF_WAR =
            BLOCKS.register("vessel_of_war",
                    () -> new SummoningVesselBlock(DivineVessels.WAR,
                            vesselProperties(MapColor.TERRACOTTA_ORANGE)));

    /// Placed by the dead-tree feature, cradled on a branch.
    public static final RegistrySupplier<Block> VESSEL_OF_MALICE =
            BLOCKS.register("vessel_of_malice",
                    () -> new SummoningVesselBlock(DivineVessels.MALICE,
                            vesselProperties(MapColor.COLOR_BLACK)));

    public static final RegistrySupplier<Block> MALICIOUS_GLOCKENSPIEL =
            BLOCKS.register("malicious_glockenspiel", () -> new MaliciousGlockenspielBlock(
                    BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_PURPLE)
                            .strength(2.0f).sound(SoundType.METAL).noOcclusion()));

    private ModBlocks() {
    }

    /// Shared properties for every vessel.
    ///
    /// Three of these are load-bearing rather than cosmetic:
    ///
    /// - `noLootTable` makes "shatters and drops nothing" a property of the block instead of a data
    ///   file that has to exist and stay correct. A vessel that dropped itself would be a boss
    ///   summon you could carry home.
    /// - a low explosion resistance keeps creepers and TNT as legitimate ways to open one, which is
    ///   what "by any means" is supposed to mean.
    /// - `PushReaction.DESTROY` means a piston breaks a vessel rather than relocating it. Being able
    ///   to push one somewhere convenient — into a walled pit, or off the arena entirely — would
    ///   turn both encounters into a construction problem.
    private static BlockBehaviour.Properties vesselProperties(MapColor colour) {
        return BlockBehaviour.Properties.of()
                .mapColor(colour)
                .strength(0.6f, 0.6f)
                .sound(SoundType.DECORATED_POT)
                .pushReaction(PushReaction.DESTROY)
                .noOcclusion()
                .noLootTable();
    }

    /// Every registered vessel, for the creative tab and for the check harness.
    public static List<RegistrySupplier<Block>> vessels() {
        return List.of(VESSEL_OF_WAR, VESSEL_OF_MALICE);
    }

    /// The summon a registered block carries, if it is a vessel at all. Used by the harness to check
    /// the block-to-summon wiring without a live level.
    public static @Nullable VesselSummon summonOf(Block block) {
        return block instanceof SummoningVesselBlock vessel ? vessel.summon() : null;
    }
}
