package com.cleannrooster.divineencounters.encounter.vessel;

import com.cleannrooster.divineencounters.DivineEncounters;
import com.cleannrooster.divineencounters.registry.ModEntities;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvents;

/// The two vessels, as data.
///
/// Companion to {@link com.cleannrooster.divineencounters.omen.DivineOmens}: that file describes the
/// bosses you *ask* for, this one describes the bosses you find and let out. They are separate
/// routes to the same encounters on purpose — an omen is deliberate and answers a prayer, a vessel
/// is a thing you stumbled on and chose to hit.
///
/// Sounds are vanilla throughout. Not laziness: a shattering pot already sounds exactly like a
/// shattering pot, and a bespoke event would need two ogg variants before `soundCheck` would accept
/// it.
public final class DivineVessels {
    private DivineVessels() {
    }

    /// Stands on the altar at the centre of the pedestal arena. She flies, so she comes straight up
    /// out of it.
    public static final VesselSummon WAR = new VesselSummon(
            DivineEncounters.id("vessel_of_war"),
            () -> ModEntities.VISAGE_OF_WAR.get(),
            VesselSummon.Arrival.HOVER_ABOVE,
            ParticleTypes.ELECTRIC_SPARK,
            ParticleTypes.CRIT,
            () -> SoundEvents.DECORATED_POT_SHATTER,
            () -> SoundEvents.RESPAWN_ANCHOR_AMBIENT,
            "vessel.divine_encounters.war.shattered",
            "vessel.divine_encounters.war.probe",
            // Generous: the arena is 51 blocks across and one Visage in it is the encounter.
            48.0);

    /// Cradled in the branches of a dead tree. Malice walks, so it arrives on the ground nearby —
    /// and since it is the boss whose entire mechanic is not knowing where it is, arriving beside
    /// you rather than out of the pot is also the honest version.
    public static final VesselSummon MALICE = new VesselSummon(
            DivineEncounters.id("vessel_of_malice"),
            () -> ModEntities.VISAGE_OF_MALICE.get(),
            VesselSummon.Arrival.GROUND_NEARBY,
            ParticleTypes.SCULK_CHARGE_POP,
            ParticleTypes.SQUID_INK,
            () -> SoundEvents.DECORATED_POT_SHATTER,
            () -> SoundEvents.SCULK_CATALYST_BLOOM,
            "vessel.divine_encounters.malice.shattered",
            "vessel.divine_encounters.malice.probe",
            // Tighter than War's: dead trees are scattered through forests, and two of them within
            // 48 blocks should not be able to lock each other out.
            32.0);
}
