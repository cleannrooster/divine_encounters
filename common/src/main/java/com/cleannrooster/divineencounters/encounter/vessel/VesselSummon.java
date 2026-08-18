package com.cleannrooster.divineencounters.encounter.vessel;

import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;

import java.util.function.Supplier;

/// What a summoning vessel is holding, as data.
///
/// The vessel block itself has no boss-specific behaviour: it is a pot that notices it has stopped
/// existing. Everything that makes shattering the Vessel of War different from shattering the
/// Vessel of Malice is here, which is what lets a third one be a template entry plus an entry in
/// {@link DivineVessels}.
///
/// @param id           registry-style identifier, for logging
/// @param boss         what comes out
/// @param arrival      where it enters relative to the vessel — the one thing that genuinely
///                     differs per boss, because a hovering duellist and a ground predator cannot
///                     both arrive in the same place
/// @param idleCue      ambient particle while the vessel is intact; client-side only
/// @param shatterCue   the burst on breaking
/// @param shatterSound played at the vessel
/// @param probeSound   played when a player touches an intact vessel empty-handed
/// @param shatterKey   translation key announced to nearby players once the boss is out
/// @param probeKey     translation key for the empty-handed probe
/// @param guardRadius  how far to look for a living copy of the boss before spawning another
public record VesselSummon(
        ResourceLocation id,
        Supplier<EntityType<? extends Mob>> boss,
        Arrival arrival,
        ParticleOptions idleCue,
        ParticleOptions shatterCue,
        Supplier<SoundEvent> shatterSound,
        Supplier<SoundEvent> probeSound,
        String shatterKey,
        String probeKey,
        double guardRadius
) {
    /// How the boss enters. Both options place it somewhere it actually fits — neither teleports it
    /// into a wall, and neither drops it on the player's head.
    public enum Arrival {
        /// Straight up out of the vessel, for anything that flies. The arena's whole top is open,
        /// so the only reason this can fail is a player having built over the altar.
        HOVER_ABOVE,
        /// On the ground a few blocks off, for anything that walks. Deliberately *not* at the
        /// vessel: a ground predator that appears standing on a tree branch reads as a bug, and
        /// arriving beside you rather than on top of you is the fairer beat.
        GROUND_NEARBY
    }
}
