package com.cleannrooster.divineencounters.blueprint;

import com.cleannrooster.bossblueprint.api.attack.AttackTiming;
import com.cleannrooster.bossblueprint.api.attack.DirectionalSweepAttack;
import com.cleannrooster.bossblueprint.api.attack.HitRepeatMode;
import com.cleannrooster.bossblueprint.api.attack.LaneAttack;
import com.cleannrooster.bossblueprint.api.attack.LaneTravel;
import com.cleannrooster.bossblueprint.api.attack.SphericalPulseAttack;
import com.cleannrooster.bossblueprint.api.attack.TrackingProfile;
import com.cleannrooster.bossblueprint.api.datapack.DatapackAttackDefinition;
import com.cleannrooster.bossblueprint.api.datapack.DatapackAttackVisual;
import com.cleannrooster.bossblueprint.api.geometry.AreaVolume;
import com.cleannrooster.bossblueprint.api.geometry.AttackOriginOffset;
import com.cleannrooster.bossblueprint.api.geometry.LaneVolume;
import com.cleannrooster.bossblueprint.api.geometry.SweepDirection;
import com.cleannrooster.bossblueprint.api.geometry.SweepProgressCurve;
import com.cleannrooster.bossblueprint.api.geometry.SweepVolume;
import com.cleannrooster.divineencounters.DivineEncounters;
import com.cleannrooster.divineencounters.combat.DirectionalAttack;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import org.jetbrains.annotations.Nullable;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

/// The geometry every Divine Encounters attack actually runs on.
///
/// This is not a study any more. {@link com.cleannrooster.divineencounters.combat.AttackExecution}
/// hands one of these to Boss Blueprint API when a boss commits, and from that moment the API owns
/// the danger volume, the wind-up telegraph, the slash, and the claim ordering. The mod keeps what
/// is genuinely its own: which attack to throw, damage, knockback, sound, animation, and the
/// attacker's own motion.
///
/// The definitions here were derived from `VisageAttacks` and `MaliceAttacks` and verified against
/// them position by position — `./gradlew :common:blueprintCheck` reports the disagreement, which is
/// 0.00% on every attack, on both the whole volume and tick by tick.
///
/// ### Templates, not runnable definitions
///
/// Everything below is authored at **scale 1.0** with its origin offset held separately, because
/// two things a definition cannot know are decided at the moment a boss swings:
///
/// - **Scale.** `AttackGeometry` multiplies every dimension by `attacker.getScale()`, and both
///   bosses carry a configurable scale attribute. A static definition baked at the default would
///   quietly stop matching the moment somebody retuned `visage_of_war.scale`.
/// - **The origin.** The mod measures its offsets from the attacker's *feet*; the API measures from
///   the *bounding-box centre*, which moves with scale and with pose.
///
/// {@link #resolve} settles both against the live attacker, so the volume a player is standing in
/// is derived from the same numbers `VisageAttacks` authors, at the size the creature currently is.
/// A template's own {@link AttackOriginOffset} is {@link AttackOriginOffset#ZERO} and unused.
public final class BlueprintAttacks {
    private BlueprintAttacks() {
    }

    /// One authored attack's shape, at scale 1.0, with a zero origin offset.
    ///
    /// The origin deliberately is **not** here. It used to be, restated from the numbers in
    /// `VisageAttacks`, and restating them is exactly how it went wrong: `DirectionalAttack.origin`
    /// takes `(forward, lateral, vertical)` and it was transcribed as `(lateral, vertical,
    /// forward)`, which permuted every attack's origin in the game without changing any shape --
    /// so every shape comparison still read 0.00%. {@link #resolve} now reads the offsets off the
    /// attack itself, where there is only one copy of them to be wrong.
    public record Template(DatapackAttackDefinition definition) {
    }

    /// Keyed by the {@link DirectionalAttack}'s own id, so the execution can look up the geometry
    /// for whatever the controller chose without either side holding a reference to the other.
    private static final Map<ResourceLocation, Template> TEMPLATES = new LinkedHashMap<>();

    /// Ribbon smoothness. Segment counts change how round the telegraph looks and nothing else --
    /// the hit test is analytical either way.
    private static final int SEGMENTS = 32;
    private static final int RINGS = 4;

    /// Every replica commits its aim the moment it starts, because every original does.
    ///
    /// This looks like a downgrade next to `TrackingMode.REDUCED` and is the faithful reading.
    /// `AttackRunner.start` captures its frame once, on the first wind-up tick, and never re-aims
    /// it; `TrackingMode` caps how fast the boss's *body* may turn and has no effect on the
    /// committed volume. A blueprint `TrackingProfile` turns the volume itself, so copying the
    /// mod's numbers across would make every attack strictly more homing than it has ever been.
    private static final TrackingProfile COMMITTED = TrackingProfile.locksOnCommit(0.0f);

    /// A template's visual is never used: {@link #resolve} replaces it with the attack's own
    /// particle. It exists because a definition cannot be constructed without one, and it names a
    /// vanilla type so a template can still be built in a bare JVM with no registries -- which is
    /// what lets `blueprintCheck` run outside the game.
    private static final DatapackAttackVisual PLACEHOLDER_VISUAL =
            new DatapackAttackVisual(ResourceLocation.withDefaultNamespace("crit"), SEGMENTS, RINGS);

    // =====================================================================================
    //  Visage of War
    // =====================================================================================

    static {
        // --- directional sweeps ---------------------------------------------------------------
        // SweepVolume and AttackGeometry's ARC family agree on every convention that matters: the
        // arc is centred on the captured facing, positive angles run toward the attacker's right,
        // LEFT_TO_RIGHT starts at -arc/2, the active window divides into one angular slice per
        // active tick, and a victim is claimed once. The mod's `verticalExtent` is a full thickness
        // about the swing plane, which is exactly `bottomOffset = -height/2`.

        sweep("wing_sweep", new AttackTiming(9, 7, 10),
                new SweepVolume(0.9, 3.9, 105.0, -1.2, 2.4),
                SweepDirection.RIGHT_TO_LEFT, SweepProgressCurve.FORCEFUL, 0.0);

        sweep("sundering_sweep", new AttackTiming(25, 10, 19),
                new SweepVolume(0.8, 5.6, 162.0, -1.5, 3.0),
                SweepDirection.LEFT_TO_RIGHT, SweepProgressCurve.FORCEFUL, 0.0);

        // Descending Cut is the steep diagonal, and the whole attack is the 68-degree plane roll.
        // The vertical extent stays the authored 2.0 -- the blade's thickness -- rather than being
        // inflated to cover the vertical space the swing crosses, because the arc supplies that
        // itself. The pocket underneath is the thing a player ducks into.
        //
        // Its withYawOffset(-8) is not here: AttackGeometry.capture folds a swing's yaw offset into
        // the captured facing, and the execution passes that facing through.
        sweep("descending_cut", new AttackTiming(17, 7, 14),
                new SweepVolume(0.7, 4.2, 120.0, -1.0, 2.0),
                SweepDirection.RIGHT_TO_LEFT, SweepProgressCurve.FORCEFUL, 68.0);

        // FRONTAL_CONE is not a cone in the breath sense -- it is an 80-degree annular wedge that
        // resolves its whole span at once, which is exactly a sweep with ONE active tick, because
        // `dangerWindowAt` then returns the full window. The authored 6/3/7 becomes 6/1/9 so the
        // total stays sixteen ticks; that is not a shortening, because AttackShape.isSwept() is
        // false for a frontal cone and the mod's remaining two active ticks were already inert.
        sweep("pressing_advance", new AttackTiming(6, 1, 9),
                new SweepVolume(0.0, 2.4, 80.0, -1.2, 2.4),
                SweepDirection.LEFT_TO_RIGHT, SweepProgressCurve.STEADY, 0.0);

        // Heaven's Reprisal: three cuts, each a wider ring than the last. Both radii grow, so
        // the safe pocket underneath her grows too -- which is the counterplay, and it only works
        // if the inner radius is authored as carefully as the outer one.
        // All three travel the same way. The clips re-cock to the identical pose before each cut
        // rather than alternating, so a swing authored to reverse would be drawn crossing the arc
        // the blade is visibly winding back through.
        sweep("reprisal_opening", new AttackTiming(27, 8, 20),
                new SweepVolume(0.9, 4.6, 270.0, -1.5, 3.0),
                SweepDirection.RIGHT_TO_LEFT, SweepProgressCurve.FORCEFUL, 0.0);
        sweep("reprisal_second", new AttackTiming(0, 8, 20),
                new SweepVolume(1.6, 6.0, 270.0, -1.6, 3.2),
                SweepDirection.RIGHT_TO_LEFT, SweepProgressCurve.FORCEFUL, 0.0);
        sweep("reprisal_final", new AttackTiming(0, 8, 15),
                new SweepVolume(2.6, 7.6, 270.0, -1.7, 3.4),
                SweepDirection.RIGHT_TO_LEFT, SweepProgressCurve.FORCEFUL, 0.0);

        // --- lanes: the thrusts ---------------------------------------------------------------
        // LaneVolume.thrust(inner, reach, width, height) is the mod's THRUST_LANE exactly: a
        // corridor of constant width from a dead zone out to full reach, its vertical extent
        // centred on the origin. LaneTravel.EXTENDING advances the dangerous tip across the active
        // window on the authored curve, which is what lets a thrust be stepped out of after it
        // commits.

        lane("lance_thrust", new AttackTiming(13, 5, 11),
                LaneVolume.thrust(0.8, 5.6, 1.8, 1.9),
                LaneTravel.EXTENDING, SweepProgressCurve.LUNGE, 0.0);

        // Heaven's Divide is a lane rolled onto its side: at 78 degrees the authored 5.0 width
        // reads as the blade's height and the 2.6 extent as its horizontal thickness, which is the
        // tall narrow wall of force the attack is.
        lane("heavens_divide", new AttackTiming(27, 8, 24),
                LaneVolume.thrust(1.0, 11.0, 5.0, 2.6),
                LaneTravel.EXTENDING, SweepProgressCurve.LUNGE, 78.0);

        // --- lanes: the charges ---------------------------------------------------------------
        // A CHARGE_PATH inflates the victim box by half its width on BOTH horizontal axes, so the
        // mod's charge volume is a square prism carried by the body -- carried(w, w, height), with
        // LaneTravel.WHOLE because the corridor does not grow, the creature moves.
        //
        // The vertical placement looks like a mistake and is not: AttackExecution re-anchors a
        // following frame to attacker.position() plus the raw authored vertical offset, so all
        // three charges sit on the floor and threaten only half their extent upward.
        //
        // A carried lane also covers the ground crossed since the previous tick, which is the mod's
        // segment clip in a different shape.

        lane("valkyries_passage", new AttackTiming(15, 16, 17),
                LaneVolume.carried(2.4, 2.4, 2.8),
                LaneTravel.WHOLE, SweepProgressCurve.STEADY, 0.0);

        lane("transition_pass", new AttackTiming(12, 14, 2),
                LaneVolume.carried(2.6, 2.6, 3.0),
                LaneTravel.WHOLE, SweepProgressCurve.STEADY, 0.0);

        // --- spherical pulses -------------------------------------------------------------------
        // AttackGeometry.hitsRadial clamps the victim box to the origin and compares the squared
        // distance against the reach; AreaVolume.intersects on a SPHERE does the same closest-point
        // test. These are the same predicate written twice.

        sphere("judgment_fall_impact", new AttackTiming(0, 3, 12), 3.0);

        // The bolt: a small footprint where she plants the lance, and the real blast where it
        // lands. The second is detonated by the bolt itself, at a position rather than on her.
        sphere("divine_bolt", new AttackTiming(24, 3, 18), 1.9);
        sphere("divine_bolt_burst", new AttackTiming(0, 3, 10), 3.6);

        // =================================================================================
        //  Visage of Malice
        // =================================================================================

        sweep("hooking_swipe", new AttackTiming(8, 5, 9),
                new SweepVolume(0.7, 3.2, 115.0, -1.1, 2.2),
                SweepDirection.LEFT_TO_RIGHT, SweepProgressCurve.STEADY, 0.0);

        // Raking Backhand's withYawOffset(150) rides in the captured facing, like every yaw offset.
        sweep("raking_backhand", new AttackTiming(12, 6, 13),
                new SweepVolume(0.6, 3.4, 150.0, -1.2, 2.4),
                SweepDirection.RIGHT_TO_LEFT, SweepProgressCurve.STEADY, 0.0);

        sweep("black_sweep", new AttackTiming(22, 8, 18),
                new SweepVolume(0.8, 5.0, 140.0, -1.4, 2.8),
                SweepDirection.RIGHT_TO_LEFT, SweepProgressCurve.STEADY, 0.0);

        // 172 degrees -- the widest arc in the mod, and still inside the API's rule that a
        // directional sweep stays under a full circle.
        sweep("crescent_of_spite", new AttackTiming(26, 10, 20),
                new SweepVolume(1.0, 5.4, 172.0, -1.5, 3.0),
                SweepDirection.LEFT_TO_RIGHT, SweepProgressCurve.STEADY, 0.0);

        lane("needle_thrust", new AttackTiming(11, 4, 10),
                LaneVolume.thrust(0.6, 4.6, 1.0, 1.4),
                LaneTravel.EXTENDING, SweepProgressCurve.STEADY, 0.0);

        // Backbite's corridor is rolled twenty degrees. The ambush mechanic is not the API's
        // business and transfers untouched: the position comes from SuperpositionController, and an
        // execution is happy to start from wherever the boss resolved.
        lane("backbite", new AttackTiming(14, 5, 16),
                LaneVolume.thrust(0.5, 4.2, 1.5, 2.0),
                LaneTravel.EXTENDING, SweepProgressCurve.STEADY, 20.0);

        lane("horn_rush", new AttackTiming(16, 14, 15),
                LaneVolume.carried(1.9, 1.9, 2.2),
                LaneTravel.WHOLE, SweepProgressCurve.STEADY, 0.0);

        sphere("low_pounce", new AttackTiming(9, 3, 10), 2.2);
        sphere("grudge", new AttackTiming(0, 3, 8), 3.0);
        sphere("pounce_strike", new AttackTiming(20, 4, 14), 3.0);

        sphere("spite_bolt", new AttackTiming(21, 3, 16), 1.6);
        sphere("spite_bolt_burst", new AttackTiming(0, 3, 9), 3.2);
    }

    // =====================================================================================
    //  Resolution
    // =====================================================================================

    /// The runnable definition for an attack about to be thrown by this creature.
    ///
    /// @param positional true when the attack resolves at a remembered world position rather than
    ///                   on the attacker -- Grudge. The origin offset is dropped, because the
    ///                   caller's frame already carries it.
    /// @return null when the attack has no blueprint geometry, which is a bug rather than a
    ///         fallback: every registered attack should have one
    public static @Nullable DatapackAttackDefinition resolve(
            DirectionalAttack attack,
            LivingEntity attacker,
            boolean positional
    ) {
        Template template = TEMPLATES.get(attack.id());
        if (template == null) {
            return null;
        }
        double scale = attacker.getScale();
        // getBbHeight is already scaled, which is what makes this track a live scale change rather
        // than a value baked at class-load.
        double centre = attacker.getBbHeight() * 0.5;
        // Straight off the attack, in the API's own axis order. Handedness biases the lateral
        // offset exactly as `AttackGeometry.capture` does, so a right-handed lance leaves the right
        // shoulder here for the same reason it does there.
        AttackOriginOffset offset = positional
                ? AttackOriginOffset.ZERO
                : new AttackOriginOffset(
                        attack.offsetLateral() * attack.swing().handedness().lateralSign() * scale,
                        attack.offsetVertical() * scale - centre,
                        attack.offsetForward() * scale);
        return rebuild(template.definition(), scale, offset,
                visual(attack), repeatMode(attack));
    }

    /// The templates, for the parity harness. Keyed by the mod attack id each one replicates.
    public static Map<ResourceLocation, Template> templates() {
        return Map.copyOf(TEMPLATES);
    }

    /// Rebuilds a template at a scale, with the runtime's origin, particle, and repeat rule.
    ///
    /// A record per swing rather than a cached one: the numbers depend on the creature's live size,
    /// and a handful of small allocations once per attack is not worth a cache that could go stale.
    public static DatapackAttackDefinition rebuild(
            DatapackAttackDefinition template,
            double scale,
            AttackOriginOffset offset,
            DatapackAttackVisual visual,
            HitRepeatMode repeat
    ) {
        return switch (template) {
            case DatapackAttackDefinition.DirectionalSweep value ->
                    new DatapackAttackDefinition.DirectionalSweep(
                            new DirectionalSweepAttack(
                                    value.attack().id(), value.attack().timing(), COMMITTED,
                                    value.attack().volume().scaled(scale), value.attack().direction(),
                                    value.attack().curve(), repeat),
                            visual, offset, Optional.empty(),
                            value.followPitch(), value.rollDegrees());
            case DatapackAttackDefinition.Lane value ->
                    new DatapackAttackDefinition.Lane(
                            new LaneAttack(
                                    value.attack().id(), value.attack().timing(), COMMITTED,
                                    value.attack().volume().scaled(scale), value.attack().travel(),
                                    value.attack().curve(), repeat),
                            visual, offset, Optional.empty(),
                            value.followPitch(), value.rollDegrees());
            case DatapackAttackDefinition.SphericalPulse value ->
                    new DatapackAttackDefinition.SphericalPulse(
                            new SphericalPulseAttack(
                                    value.attack().id(), value.attack().timing(),
                                    value.attack().volume().scaled(scale)),
                            visual, offset, Optional.empty());
            default -> throw new IllegalStateException(
                    "No runtime rebuild for blueprint family " + template.getClass().getSimpleName());
        };
    }

    /// The attack's own particle, carried through with its colour.
    ///
    /// `DatapackAttackVisual.of` takes a configured effect rather than a particle type name, which
    /// is the only form a tinted particle survives — a gold sweep and a violet one are the same
    /// code in this mod, and the difference is entirely in the options object.
    private static DatapackAttackVisual visual(DirectionalAttack attack) {
        ParticleOptions particle = attack.particles().primary().get();
        return DatapackAttackVisual.of(particle, SEGMENTS, RINGS);
    }

    /// The mod's multi-hit flag in the API's vocabulary. Nothing authors multi-hit today, so this
    /// resolves to `ONCE_PER_ATTACK` throughout — but the mapping is here so an attack that opts in
    /// later does not silently keep claiming once.
    private static HitRepeatMode repeatMode(DirectionalAttack attack) {
        return attack.multiHit() ? HitRepeatMode.ONCE_PER_ACTIVE_TICK : HitRepeatMode.ONCE_PER_ATTACK;
    }

    // =====================================================================================
    //  Authoring
    // =====================================================================================

    private static void sweep(
            String path,
            AttackTiming timing,
            SweepVolume volume,
            SweepDirection direction,
            SweepProgressCurve curve,
            double rollDegrees
    ) {
        register(path, new DatapackAttackDefinition.DirectionalSweep(
                new DirectionalSweepAttack(DivineEncounters.id(path), timing, COMMITTED,
                        volume, direction, curve, HitRepeatMode.ONCE_PER_ATTACK),
                PLACEHOLDER_VISUAL, AttackOriginOffset.ZERO, Optional.empty(),
                // followPitch: AttackAim tilts every non-radial attack by the boss's own aim
                // channel, and a blueprint sweep takes its pitch from the rotation captured at
                // commit -- the same rotation the mod's own frame carries.
                true, rollDegrees));
    }

    private static void lane(
            String path,
            AttackTiming timing,
            LaneVolume volume,
            LaneTravel travel,
            SweepProgressCurve curve,
            double rollDegrees
    ) {
        register(path, new DatapackAttackDefinition.Lane(
                new LaneAttack(DivineEncounters.id(path), timing, COMMITTED,
                        volume, travel, curve, HitRepeatMode.ONCE_PER_ATTACK),
                PLACEHOLDER_VISUAL, AttackOriginOffset.ZERO, Optional.empty(),
                true, rollDegrees));
    }

    private static void sphere(
            String path,
            AttackTiming timing,
            double radius
    ) {
        register(path, new DatapackAttackDefinition.SphericalPulse(
                new SphericalPulseAttack(DivineEncounters.id(path), timing,
                        AreaVolume.pulseSphere(radius)),
                PLACEHOLDER_VISUAL, AttackOriginOffset.ZERO, Optional.empty()));
    }

    private static void register(String path, DatapackAttackDefinition definition) {
        Template previous = TEMPLATES.putIfAbsent(DivineEncounters.id(path),
                new Template(definition));
        if (previous != null) {
            throw new IllegalStateException("Duplicate blueprint template: " + path);
        }
    }

}
