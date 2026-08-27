package com.cleannrooster.divineencounters.blueprint;

import com.cleannrooster.bossblueprint.api.attack.HitRepeatMode;
import com.cleannrooster.bossblueprint.api.attack.LaneTravel;
import com.cleannrooster.bossblueprint.api.datapack.DatapackAttackDefinition;
import com.cleannrooster.bossblueprint.api.datapack.AttackTick;
import com.cleannrooster.bossblueprint.api.datapack.AttackTickResolver;
import com.cleannrooster.bossblueprint.api.datapack.DatapackAttackVisual;
import com.cleannrooster.bossblueprint.api.geometry.AreaVolume;
import com.cleannrooster.bossblueprint.api.geometry.AttackOriginOffset;
import com.cleannrooster.bossblueprint.api.geometry.LaneVolume;
import com.cleannrooster.bossblueprint.api.geometry.SweepDirection;
import com.cleannrooster.bossblueprint.api.geometry.SweepProgressCurve;
import com.cleannrooster.bossblueprint.api.geometry.SweepProgressWindow;
import com.cleannrooster.bossblueprint.api.geometry.SweepVolume;
import com.cleannrooster.divineencounters.DivineEncounters;
import com.cleannrooster.divineencounters.combat.AttackFrame;
import com.cleannrooster.divineencounters.combat.AttackRegistry;
import com.cleannrooster.divineencounters.combat.AttackGeometry;
import com.cleannrooster.divineencounters.combat.AttackPlane;
import com.cleannrooster.divineencounters.combat.AttackShape;
import com.cleannrooster.divineencounters.combat.DirectionalAttack;
import com.cleannrooster.divineencounters.combat.DivineAttacks;
import com.cleannrooster.divineencounters.combat.SwingDynamics;
import com.cleannrooster.divineencounters.combat.SwingPath;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec2;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/// Verifies that the geometry the bosses now fight on still matches the geometry `VisageAttacks`
/// and `MaliceAttacks` author. Run from the `blueprintCheck` Gradle task.
///
/// This stopped being a study when the bosses started running these volumes for real. It is now the
/// regression test standing between a retuned number in `VisageAttacks` and a fight whose danger
/// quietly stops matching it: the mod's own `AttackGeometry` is no longer consulted at runtime, so
/// without this nothing would notice the two drifting apart.
///
/// Every claim here is of the form "this volume is that volume", which is testable rather than
/// arguable: put both predicates over the same grid and count where they disagree.
///
/// ### Why the strict comparison samples points, not player boxes
///
/// The two hit tests take different routes to the same volume. `AttackGeometry` tests the victim's
/// *centre* against the shape and pads by the box's own half-extent; the API intersects the actual
/// box. Those are two approximations of "does this box overlap", they differ by a fraction of a
/// block at the skin, and neither is the thing under test. Shrink the victim to a point and both
/// collapse to the same question — is this position inside the volume. The player-box rate is
/// reported alongside as the practical consequence.
///
/// The templates are resolved through the same `BlueprintAttacks.rebuild` the game calls, at each
/// boss's default scale, so a scaling bug fails here rather than in the arena.
public final class BlueprintCheck {
    private static final double STEP = 0.25;
    private static final double VERTICAL_STEP = 0.25;
    private static final double EXTENT = 9.0;
    private static final double VERTICAL_EXTENT = 4.0;

    /// Nudges every sample off the round numbers.
    ///
    /// Without it the grid lands exactly on volume boundaries — a 0.25 step against a 6.25-block
    /// reach and a 1.75-block band edge coincides constantly — and the two systems resolve an exact
    /// tie differently often enough to swamp the measurement. Every boundary tie is a coin flip
    /// about a position of zero thickness; the question worth asking is about the volume.
    private static final double JITTER = 0.0137;

    private static final Vec3 ORIGIN = new Vec3(0.0, 3.0, 0.0);
    private static final Vec3 NORTH = new Vec3(0.0, 0.0, 1.0);

    /// The scales the two bosses ship at. The runtime resolves against the creature's live scale
    /// attribute rather than a baked constant, so these are a default and not a hidden coupling.
    private static final double WAR = 1.6;
    private static final double MALICE = 1.25;

    private static int failures;

    public static void main(String[] args) {
        // Touching the class is half the test. Every volume record validates in its compact
        // constructor, so a template with an impossible arc or a zero height throws here rather
        // than the first time a boss swings.
        System.out.println("blueprint templates registered: " + BlueprintAttacks.templates().size());
        coverage();
        agreement();
        drawability();
        System.out.println();
        System.out.println("disagreement between the mod's authored geometry and the volume the"
                + " bosses fight on, as a share of the volume");
        System.out.printf("%-22s %12s %12s %12s%n", "attack", "volume", "per-tick", "player-box");

        // --- directional sweeps ----------------------------------------------------------------
        // Numbers repeated from VisageAttacks/MaliceAttacks on purpose, the same way GeometryCheck
        // repeats them: the check is only worth anything if it fails when the two drift apart.
        sweep("wing_sweep",
                SwingPath.rightToLeft(105.0f).withDynamics(SwingDynamics.FORCEFUL),
                3.9, 0.9, 2.4, WAR, 7);
        sweep("sundering_sweep",
                SwingPath.leftToRight(162.0f).withDynamics(SwingDynamics.FORCEFUL),
                5.6, 0.8, 3.0, WAR, 10);
        sweep("hooking_swipe", SwingPath.leftToRight(115.0f), 3.2, 0.7, 2.2, MALICE, 5);
        sweep("raking_backhand", SwingPath.rightToLeft(150.0f), 3.4, 0.6, 2.4, MALICE, 6);
        sweep("black_sweep", SwingPath.rightToLeft(140.0f), 5.0, 0.8, 2.8, MALICE, 8);
        sweep("crescent_of_spite", SwingPath.leftToRight(172.0f), 5.4, 1.0, 3.0, MALICE, 10);

        // Heaven's Reprisal: three cuts of the same 270-degree arc on widening rings. Both radii
        // grow, so the safe pocket under her grows with them -- the check is what keeps that
        // promise honest against the numbers VisageAttacks authors.
        sweep("reprisal_opening",
                SwingPath.rightToLeft(270.0f).withDynamics(SwingDynamics.FORCEFUL),
                4.6, 0.9, 3.0, WAR, 8);
        sweep("reprisal_second",
                SwingPath.rightToLeft(270.0f).withDynamics(SwingDynamics.FORCEFUL),
                6.0, 1.6, 3.2, WAR, 8);
        sweep("reprisal_final",
                SwingPath.rightToLeft(270.0f).withDynamics(SwingDynamics.FORCEFUL),
                7.6, 2.6, 3.4, WAR, 8);

        // Pressing Advance is a frontal cone: it resolves its whole span at once, which is a sweep
        // of exactly one active tick. The two columns are then the same measurement.
        cone("pressing_advance", 80.0f, 2.4, 0.0, 2.4, WAR);

        // The rolled diagonal. Both sides approximate once the plane leaves the level — the mod
        // pads a centre test, the API samples the box — so this is held to a looser limit.
        diagonal("descending_cut",
                SwingPath.overhead(120.0f, AttackPlane.DIAGONAL_STEEP)
                        .withDynamics(SwingDynamics.FORCEFUL),
                4.2, 0.7, 2.0, WAR, 7);

        // --- lanes: the thrusts ----------------------------------------------------------------
        // The per-tick column is the extension: at active tick k of n, the mod's tip and the
        // blueprint's have reached the same distance.
        thrust("lance_thrust", SwingPath.lane(0.0f).withDynamics(SwingDynamics.LUNGE),
                5.6, 0.8, 1.8, 1.9, WAR, 5);
        thrust("needle_thrust", SwingPath.lane(0.0f), 4.6, 0.6, 1.0, 1.4, MALICE, 4);
        thrust("backbite", SwingPath.lane(20.0f), 4.2, 0.5, 1.5, 2.0, MALICE, 5);
        thrust("heavens_divide", SwingPath.lane(78.0f).withDynamics(SwingDynamics.LUNGE),
                11.0, 1.0, 5.0, 2.6, WAR, 8);

        // --- lanes: the charges ----------------------------------------------------------------
        charge("valkyries_passage", 2.4, 2.8, WAR);
        charge("transition_pass", 2.6, 3.0, WAR);
        charge("horn_rush", 1.9, 2.2, MALICE);

        // --- spherical pulses ------------------------------------------------------------------
        sphere("judgment_fall_impact", 3.0, WAR);
        sphere("low_pounce", 2.2, MALICE);
        sphere("grudge", 3.0, MALICE);
        sphere("pounce_strike", 3.0, MALICE);

        // The bolts: the cast's own footprint, and the blast where it lands.
        sphere("divine_bolt", 1.9, WAR);
        sphere("divine_bolt_burst", 3.6, WAR);
        sphere("spite_bolt", 1.6, MALICE);
        sphere("spite_bolt_burst", 3.2, MALICE);

        System.out.println();
        if (failures > 0) {
            System.out.println(failures + " check(s) failed");
            System.exit(1);
        }
        System.out.println("all checks passed");
    }

    /// Every attack a boss can throw must have blueprint geometry, and nothing may be orphaned.
    ///
    /// This is the failure that would otherwise be invisible: an attack added to `VisageAttacks`
    /// with no template here still registers, still animates, still plays its sounds, and simply
    /// never hurts anybody. The runtime logs it once and swings harmlessly, which is the right
    /// behaviour in an entity tick and a terrible way to find out.
    private static void coverage() {
        DivineAttacks.bootstrap();
        var templates = BlueprintAttacks.templates().keySet();
        for (var attack : AttackRegistry.all()) {
            expect("attack " + attack.id().getPath() + " has blueprint geometry",
                    templates.contains(attack.id()));
        }
        for (var id : templates) {
            expect("blueprint template " + id.getPath() + " belongs to a registered attack",
                    AttackRegistry.get(id) != null);
        }
    }

    /**
     * Every ribbon every attack draws, on every tick of its life, must be drawable.
     *
     * <p>A ribbon is extruded along its own tangent, so a path whose consecutive points coincide has
     * no direction and the renderer refuses it — inside the client's world-render loop, which takes
     * the whole frame down. It is not enough for the geometry to be correct: it has to be geometry
     * that can be turned into a surface, at every tick, for every attack, at both bosses' scales.
     *
     * <p>Walked through `AttackTickResolver`, which is the same derivation the server runs, so this
     * sees exactly the frames a client would be sent.
     */
    private static void drawability() {
        int checked = 0;
        for (var entry : BlueprintAttacks.templates().entrySet()) {
            for (double scale : new double[]{1.0, MALICE, WAR}) {
                checked += walkTicks(entry.getKey().getPath(), entry.getValue(), scale);
            }
        }
        System.out.println("ribbon frames checked for drawability: " + checked);
    }

    private static int walkTicks(String name, BlueprintAttacks.Template template, double scale) {
        var definition = BlueprintAttacks.rebuild(template.definition(), scale,
                AttackOriginOffset.ZERO, VISUAL, HitRepeatMode.ONCE_PER_ATTACK);
        Object history = AttackTickResolver.createHistory(definition);
        int frames = 0;
        for (int tick = 0; tick < definition.timing().totalTicks(); tick++) {
            AttackTick work;
            try {
                work = AttackTickResolver.resolve(definition, ORIGIN, new Vec2(0.0f, 0.0f), tick,
                        history, null, null, AttackTickResolver.NO_GROUND);
            } catch (RuntimeException failure) {
                expect(name + " @" + scale + " tick " + tick + ": " + failure.getMessage(), false);
                continue;
            }
            for (var frame : work.ribbonFrames()) {
                frames++;
                String fault = undrawable(frame.path().name(), frame.points());
                if (fault != null) {
                    expect(name + " @" + scale + " tick " + tick + " ("
                            + frame.path() + "): " + fault, false);
                }
            }
        }
        return frames;
    }

    /// Why a path cannot be extruded, or null when it can.
    ///
    /// Baked quads and filled discs never ask for a tangent, so their points may repeat freely.
    private static String undrawable(String path, List<Vec3> points) {
        if (path.equals("BAKED_QUADS") || path.equals("FILLED_DISC")) {
            return null;
        }
        boolean closed = !path.equals("OPEN_ARC");
        if (points.size() < (closed ? 3 : 2)) {
            return "only " + points.size() + " points";
        }
        for (int index = 1; index < points.size(); index++) {
            if (points.get(index).distanceToSqr(points.get(index - 1)) <= 1.0E-12) {
                return "repeated point at index " + index + " of " + points.size()
                        + " first=" + points.getFirst() + " last=" + points.getLast();
            }
        }
        if (closed && points.getLast().distanceToSqr(points.getFirst()) <= 1.0E-12) {
            return "closed path joins onto itself at index 0";
        }
        return null;
    }

    /**
     * Every template must still describe the attack it is named after.
     *
     * <p>This is the check that was missing, and it cost a bug. Since the migration the templates
     * in `BlueprintAttacks` <em>are</em> the live geometry: `VisageAttacks` and `MaliceAttacks`
     * still state a swing direction, an arc, a reach and a timing, but at runtime nothing reads
     * them for the danger volume. Flipping a direction there therefore changes the animation the
     * designer is reasoning about and nothing the player is hit by — silently, with both files
     * looking correct in isolation.
     *
     * <p>The per-attack sampling below could not catch it either, because it compares a template
     * against numbers repeated <em>in this file</em> rather than against the mod's own definition.
     * This compares the two sources of truth directly.
     */
    private static void agreement() {
        DivineAttacks.bootstrap();
        for (DirectionalAttack attack : AttackRegistry.all()) {
            BlueprintAttacks.Template template = BlueprintAttacks.templates().get(attack.id());
            if (template == null) {
                continue;   // coverage() already reported this
            }
            String name = attack.id().getPath();
            DatapackAttackDefinition definition = template.definition();

            // The origin is no longer restated here -- resolve() reads it off the attack -- so
            // there is nothing left to disagree about and nothing to assert.
            expect(name + ": timing matches", timingMatches(attack, definition));

            if (definition instanceof DatapackAttackDefinition.DirectionalSweep sweep) {
                var volume = sweep.attack().volume();
                // The one that bit: a sweep travelling the wrong way is drawn and claimed crossing
                // the arc the blade is winding back through.
                boolean templateTravelsRight =
                        sweep.attack().direction() == SweepDirection.LEFT_TO_RIGHT;
                expect(name + ": swing direction matches",
                        templateTravelsRight == attack.swing().travelsPositive());
                expect(name + ": arc matches",
                        same(volume.arcDegrees(), attack.swing().sweepDegrees()));
                expect(name + ": reach matches",
                        same(volume.outerRadius(), attack.range())
                                && same(volume.innerRadius(), attack.innerRadius()));
                expect(name + ": band matches",
                        same(volume.height(), attack.verticalExtent())
                                && same(volume.bottomOffset(), -attack.verticalExtent() * 0.5));
                expect(name + ": curve matches",
                        curveMatches(sweep.attack().curve(), attack.swing().dynamics()));
            }
        }
    }

    private static boolean timingMatches(DirectionalAttack attack, DatapackAttackDefinition definition) {
        return definition.timing().windupTicks() == attack.windupTicks()
                && definition.timing().activeTicks() == activeTicksOf(attack)
                && definition.timing().recoveryTicks() == recoveryTicksOf(attack);
    }

    /// The frontal cone is the one shape whose timing is deliberately restated.
    ///
    /// It resolves its whole wedge on the first dangerous tick, so the blueprint authors a single
    /// active tick and lengthens the recovery to keep the total. Everything else -- including the
    /// radial impacts, which also resolve at once but do it inside their authored window -- carries
    /// its timing across unchanged.
    private static int activeTicksOf(DirectionalAttack attack) {
        return attack.shape() == AttackShape.FRONTAL_CONE ? 1 : attack.activeTicks();
    }

    private static int recoveryTicksOf(DirectionalAttack attack) {
        return attack.shape() == AttackShape.FRONTAL_CONE
                ? attack.recoveryTicks() + attack.activeTicks() - 1
                : attack.recoveryTicks();
    }

    private static boolean curveMatches(SweepProgressCurve curve, SwingDynamics dynamics) {
        return switch (dynamics) {
            case STEADY -> curve == SweepProgressCurve.STEADY;
            case FORCEFUL -> curve == SweepProgressCurve.FORCEFUL;
            case LUNGE -> curve == SweepProgressCurve.LUNGE;
        };
    }

    private static boolean same(double first, double second) {
        return Math.abs(first - second) <= 1.0E-6;
    }

    // =====================================================================================
    //  Comparisons
    // =====================================================================================

    private static void sweep(
            String name,
            SwingPath swing,
            double range,
            double innerRadius,
            double verticalExtent,
            double scale,
            int activeTicks
    ) {
        DirectionalAttack original = DirectionalAttack.builder(id(name), AttackShape.HORIZONTAL_ARC)
                .swing(swing)
                .range(range).innerRadius(innerRadius).verticalExtent(verticalExtent)
                .build();
        arc(name, original, scale, activeTicks, 0.1, 0.5);
    }

    private static void diagonal(
            String name,
            SwingPath swing,
            double range,
            double innerRadius,
            double verticalExtent,
            double scale,
            int activeTicks
    ) {
        DirectionalAttack original = DirectionalAttack.builder(id(name), AttackShape.DIAGONAL_ARC)
                .swing(swing)
                .range(range).innerRadius(innerRadius).verticalExtent(verticalExtent)
                .build();
        arc(name, original, scale, activeTicks, 2.0, 3.0);
    }

    private static void cone(
            String name,
            float span,
            double range,
            double innerRadius,
            double verticalExtent,
            double scale
    ) {
        DirectionalAttack original = DirectionalAttack.builder(id(name), AttackShape.FRONTAL_CONE)
                .swing(SwingPath.fixedSpan(span))
                .range(range).innerRadius(innerRadius).verticalExtent(verticalExtent)
                .build();
        expect(name + ": resolves in one active tick", resolved(name, scale).timing().activeTicks() == 1);
        arc(name, original, scale, 1, 0.1, 0.5);
    }

    /// Shared body for a level arc and a rolled one: the roll rides in the frame the API builds.
    private static void arc(
            String name,
            DirectionalAttack original,
            double scale,
            int activeTicks,
            double volumeLimit,
            double perTickLimit
    ) {
        DatapackAttackDefinition.DirectionalSweep definition =
                (DatapackAttackDefinition.DirectionalSweep) resolved(name, scale);
        SweepVolume volume = definition.attack().volume();
        SweepDirection direction = definition.attack().direction();
        SweepProgressCurve curve = definition.attack().curve();
        AttackFrame frame = frame(scale);
        var api = apiFrame(definition.rollDegrees());

        Tally whole = new Tally();
        Tally perTick = new Tally();
        Tally boxes = new Tally();
        forEachSample(scale, (point, box) -> {
            whole.file(AttackGeometry.hits(original, frame, 0.0f, 1.0f, point, null),
                    volume.intersects(api, point, SweepProgressWindow.FULL, direction, curve));
            boxes.file(AttackGeometry.hits(original, frame, 0.0f, 1.0f, box, null),
                    volume.intersects(api, box, SweepProgressWindow.FULL, direction, curve));
            for (int tick = 0; tick < activeTicks; tick++) {
                float from = tick / (float) activeTicks;
                float to = (tick + 1) / (float) activeTicks;
                perTick.file(AttackGeometry.hits(original, frame, from, to, point, null),
                        volume.intersects(api, point,
                                new SweepProgressWindow(from, to), direction, curve));
            }
        });
        row(name, whole, perTick, boxes);
        expect(name + ": volume matches within " + volumeLimit + "%", whole.rate() <= volumeLimit);
        expect(name + ": per-tick matches within " + perTickLimit + "%",
                perTick.rate() <= perTickLimit);
    }

    /// A lane against the mod's thrust lane, sampled per active tick as the tip advances.
    ///
    /// The mod's lane is dangerous from its dead zone out to the current tip, and so is the
    /// blueprint's, so the per-tick comparison is a growing window from zero rather than a slice.
    private static void thrust(
            String name,
            SwingPath swing,
            double range,
            double innerRadius,
            double width,
            double verticalExtent,
            double scale,
            int activeTicks
    ) {
        DirectionalAttack original = DirectionalAttack.builder(id(name), AttackShape.THRUST_LANE)
                .swing(swing)
                .range(range).innerRadius(innerRadius).width(width).verticalExtent(verticalExtent)
                .build();
        DatapackAttackDefinition.Lane definition =
                (DatapackAttackDefinition.Lane) resolved(name, scale);
        LaneVolume volume = definition.attack().volume();
        SweepProgressCurve curve = definition.attack().curve();
        AttackFrame frame = frame(scale);
        var api = apiFrame(definition.rollDegrees());

        Tally whole = new Tally();
        Tally perTick = new Tally();
        Tally boxes = new Tally();
        forEachSample(scale, (point, box) -> {
            whole.file(AttackGeometry.hits(original, frame, 0.0f, 1.0f, point, null),
                    volume.intersects(api, point, 1.0, curve));
            boxes.file(AttackGeometry.hits(original, frame, 0.0f, 1.0f, box, null),
                    volume.intersects(api, box, 1.0, curve));
            for (int tick = 0; tick < activeTicks; tick++) {
                float progress = (tick + 1) / (float) activeTicks;
                perTick.file(AttackGeometry.hits(original, frame, 0.0f, progress, point, null),
                        volume.intersects(api, point, progress, curve));
            }
        });
        row(name, whole, perTick, boxes);
        // A rolled corridor takes the sampled path on the API side and the padded-centre path on
        // the mod's, so it gets the same looser limit the rolled arc does.
        double limit = definition.rollDegrees() == 0.0 ? 0.1 : 3.0;
        expect(name + ": volume matches within " + limit + "%", whole.rate() <= limit);
        expect(name + ": extension matches within " + limit + "%", perTick.rate() <= limit);
    }

    private static void charge(String name, double width, double verticalExtent, double scale) {
        DirectionalAttack original = DirectionalAttack.builder(id(name), AttackShape.CHARGE_PATH)
                .swing(SwingPath.lane(0.0f))
                .range(5.0).innerRadius(0.0).width(width).verticalExtent(verticalExtent)
                .build();
        DatapackAttackDefinition.Lane definition =
                (DatapackAttackDefinition.Lane) resolved(name, scale);
        LaneVolume volume = definition.attack().volume();
        SweepProgressCurve curve = definition.attack().curve();
        AttackFrame frame = frame(scale);
        var api = apiFrame(0.0);
        expect(name + ": is a carried corridor", definition.attack().travel() == LaneTravel.WHOLE);

        Tally whole = new Tally();
        Tally boxes = new Tally();
        // A tighter, finer grid than the sweeps get: a charge volume is under four blocks across,
        // and its corners are the part a cylinder used to get wrong.
        forEachSample(4.0, 4.0, 0.05, 0.05, (point, box) -> {
            // previousOrigin == origin: one stationary tick of the charge, which is what a volume
            // with no travel to report can be compared against.
            whole.file(AttackGeometry.hits(original, frame, 0.0f, 1.0f, point, ORIGIN),
                    volume.intersects(api, point, 1.0, curve));
            boxes.file(AttackGeometry.hits(original, frame, 0.0f, 1.0f, box, ORIGIN),
                    volume.intersects(api, box, 1.0, curve));
        });
        row(name, whole, whole, boxes);
        expect(name + ": volume matches within 0.1%", whole.rate() <= 0.1);
    }

    private static void sphere(String name, double range, double scale) {
        DirectionalAttack original = DirectionalAttack.builder(id(name), AttackShape.RADIAL_IMPACT)
                .swing(SwingPath.fixedSpan(360.0f))
                .range(range).innerRadius(0.0)
                .build();
        AreaVolume volume =
                ((DatapackAttackDefinition.SphericalPulse) resolved(name, scale)).attack().volume();
        AttackFrame frame = frame(scale);

        Tally whole = new Tally();
        Tally boxes = new Tally();
        forEachSample(scale, (point, box) -> {
            whole.file(AttackGeometry.hits(original, frame, 0.0f, 1.0f, point, null),
                    volume.intersects(ORIGIN, point, 1.0));
            boxes.file(AttackGeometry.hits(original, frame, 0.0f, 1.0f, box, null),
                    volume.intersects(ORIGIN, box, 1.0));
        });
        row(name, whole, whole, boxes);
        // A sphere is the one family where both sides run the identical closest-point test, so the
        // player-box column is asserted exact as well.
        expect(name + ": volume is exact", whole.rate() == 0.0);
        expect(name + ": player boxes agree exactly too", boxes.rate() == 0.0);
    }

    // =====================================================================================
    //  Plumbing
    // =====================================================================================

    /// The definition the game would build for this attack, at this scale.
    ///
    /// Deliberately routed through `BlueprintAttacks.rebuild` rather than reading the template's
    /// volume directly: the scaling is part of what could break, so the check should exercise it.
    private static DatapackAttackDefinition resolved(String name, double scale) {
        BlueprintAttacks.Template template = BlueprintAttacks.templates().get(id(name));
        if (template == null) {
            failures++;
            System.out.println("  FAIL: no blueprint template registered for " + name);
            throw new IllegalStateException("missing template: " + name);
        }
        return BlueprintAttacks.rebuild(template.definition(), scale,
                AttackOriginOffset.ZERO, VISUAL, HitRepeatMode.ONCE_PER_ATTACK);
    }

    private static final DatapackAttackVisual VISUAL =
            new DatapackAttackVisual(ResourceLocation.withDefaultNamespace("crit"), 32, 4);

    /// The mod's frame at the shared origin, facing +Z, carrying the boss's scale — which is what
    /// multiplies the authored numbers up to the ones the blueprint runs.
    private static AttackFrame frame(double scale) {
        return new AttackFrame(ORIGIN, 0.0f, 0.0f, 0.0f, false, (float) scale);
    }

    /// The API's frame at the same origin, facing +Z, rolled as the definition authors.
    private static com.cleannrooster.bossblueprint.api.geometry.AttackFrame apiFrame(double roll) {
        return new com.cleannrooster.bossblueprint.api.geometry.AttackFrame(ORIGIN, NORTH, 0.0, roll);
    }

    private interface SampleConsumer {
        /// @param point a zero-extent box: the exact-volume comparison
        /// @param box   a player-sized box standing on the same position
        void accept(AABB point, AABB box);
    }

    private static void forEachSample(double scale, SampleConsumer consumer) {
        forEachSample(EXTENT * scale, VERTICAL_EXTENT, STEP, VERTICAL_STEP, consumer);
    }

    private static void forEachSample(
            double extent, double verticalExtent, double step, double verticalStep,
            SampleConsumer consumer) {
        for (double x = -extent + JITTER; x <= extent; x += step) {
            for (double z = -extent + JITTER; z <= extent; z += step) {
                for (double y = -verticalExtent + JITTER; y <= verticalExtent; y += verticalStep) {
                    double worldY = ORIGIN.y + y;
                    consumer.accept(
                            new AABB(x, worldY, z, x, worldY, z),
                            new AABB(x - 0.3, worldY - 0.9, z - 0.3, x + 0.3, worldY + 0.9, z + 0.3));
                }
            }
        }
    }

    private static final class Tally {
        int disagreements;
        int insideEither;

        void file(boolean mod, boolean api) {
            if (mod || api) {
                insideEither++;
            }
            if (mod != api) {
                disagreements++;
            }
        }

        /// Disagreement as a share of the union of the two volumes.
        ///
        /// Not a share of the sampled grid: the grid is mostly empty space both systems agree is
        /// safe, and dividing by it would report every row as a fraction of a percent and hide the
        /// one thing this is measuring.
        double rate() {
            return insideEither == 0 ? 0.0 : 100.0 * disagreements / insideEither;
        }
    }

    private static void row(String name, Tally whole, Tally perTick, Tally boxes) {
        System.out.printf("%-22s %11.2f%% %11.2f%% %11.2f%%%n",
                name, whole.rate(), perTick.rate(), boxes.rate());
    }

    private static ResourceLocation id(String path) {
        return DivineEncounters.id(path);
    }

    private static void expect(String description, boolean condition) {
        if (!condition) {
            failures++;
            System.out.println("  FAIL: " + description);
        }
    }

    private BlueprintCheck() {
    }
}
