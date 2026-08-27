package com.cleannrooster.divineencounters.blueprint;

import com.cleannrooster.divineencounters.combat.AttackShape;
import com.cleannrooster.divineencounters.combat.DirectionalAttack;
import net.minecraft.resources.ResourceLocation;

import java.util.LinkedHashMap;
import java.util.Map;

/// Standalone verification of the terrain-aware attack choice, run from the `terrainCheck` task.
///
/// The measurement itself belongs to Boss Blueprint API and is tested there. What is checked here is
/// the policy built on top of it, because every one of its failure modes is quiet:
///
/// - a boss that refuses forever is a boss a player can pace in a corner for the rest of the fight;
/// - a boss that never refuses has no counterplay in it at all, and the feature is decoration;
/// - a bias that is too weak reads as random, and one too strong turns the moveset into one attack;
/// - an attack offered at 5% clearance is a swing that visibly happens inside a wall.
///
/// None of those throw. They just make the fight worse, quietly, and only in cluttered ground.
public final class TerrainCheck {
    private static int failures;

    private static final DirectionalAttack SWEEP = attack("check_sweep", AttackShape.HORIZONTAL_ARC);
    private static final DirectionalAttack LANCE = attack("check_lance", AttackShape.THRUST_LANE);
    private static final DirectionalAttack SLAM = attack("check_slam", AttackShape.RADIAL_IMPACT);

    public static void main(String[] args) {
        patienceIsBoundedAndResets();
        openGroundChangesNothingMuch();
        clearanceBiasesTowardWhatFits();
        hopelessGroundRefusesThenRelents();
        anAlmostBuriedAttackIsNotOffered();
        theShallowestUsefulAimWins();

        if (failures > 0) {
            System.out.println(failures + " check(s) failed");
            System.exit(1);
        }
        System.out.println("all checks passed");
    }

    /// The bound that stops a corner becoming a safe room.
    private static void patienceIsBoundedAndResets() {
        var patience = new TerrainClearance.Patience();
        for (int refusal = 1; refusal <= TerrainClearance.PATIENCE; refusal++) {
            expect("refusal " + refusal + " still waits", patience.refuse());
        }
        expect("the boss stops waiting once out of patience", !patience.refuse());

        patience.satisfied();
        expect("a successful attack resets the argument", patience.refusals() == 0);
        expect("and it may wait again afterwards", patience.refuse());
    }

    /// In the open, the feature should be invisible: same attacks, same relative weights.
    private static void openGroundChangesNothingMuch() {
        var weights = weights(3.0, 2.0, 1.0);
        var aims = TerrainClearance.decide(weights, new TerrainClearance.Patience(),
                attack -> new TerrainClearance.Aimed(-20.0f, 1.0));

        expect("open ground offers everything", aims != null && weights.size() == 3);
        expect("and leaves the ordering alone",
                weights.get(SWEEP) > weights.get(LANCE) && weights.get(LANCE) > weights.get(SLAM));
        expect("and keeps the aim the boss wanted",
                aims != null && Math.abs(aims.get(SWEEP) + 20.0f) < 1.0E-4);
    }

    /// The whole point: a cramped attack loses to a clear one even when it is nominally preferred.
    private static void clearanceBiasesTowardWhatFits() {
        var weights = weights(4.0, 1.0, 1.0);
        // The sweep is the favourite and is half buried; the lance is unloved and entirely clear.
        TerrainClearance.decide(weights, new TerrainClearance.Patience(),
                attack -> attack == SWEEP
                        ? new TerrainClearance.Aimed(0.0f, 0.5)
                        : new TerrainClearance.Aimed(0.0f, 1.0));

        expect("a clear outsider beats a buried favourite",
                weights.get(LANCE) > weights.get(SWEEP));
        expect("but the buried one is still on the table", weights.containsKey(SWEEP));
    }

    /// Hopeless ground: decline, decline, decline, then commit anyway.
    private static void hopelessGroundRefusesThenRelents() {
        var patience = new TerrainClearance.Patience();
        for (int refusal = 1; refusal <= TerrainClearance.PATIENCE; refusal++) {
            var weights = weights(3.0, 2.0, 1.0);
            var aims = TerrainClearance.decide(weights, patience,
                    attack -> new TerrainClearance.Aimed(0.0f, 0.1));
            expect("refusal " + refusal + " declines to swing", aims == null);
        }

        var weights = weights(3.0, 2.0, 1.0);
        var aims = TerrainClearance.decide(weights, patience,
                attack -> new TerrainClearance.Aimed(0.0f, attack == LANCE ? 0.3 : 0.1));
        expect("out of patience, it swings anyway", aims != null);
        expect("and throws exactly one thing", weights.size() == 1);
        expect("namely the best-fitting one", weights.containsKey(LANCE));
        expect("and the argument is over", patience.refusals() == 0);
    }

    /// Being forced to swing is not licence to swing from inside a wall.
    private static void anAlmostBuriedAttackIsNotOffered() {
        var weights = weights(3.0, 2.0, 1.0);
        TerrainClearance.decide(weights, new TerrainClearance.Patience(),
                attack -> attack == SLAM
                        ? new TerrainClearance.Aimed(0.0f, 0.05)
                        : new TerrainClearance.Aimed(0.0f, 0.9));

        expect("a 5%-clear attack is not offered", !weights.containsKey(SLAM));
        expect("while the usable ones still are", weights.size() == 2);
    }

    /// The aim search should give up exactly as much of the swing as the ground charges it.
    private static void theShallowestUsefulAimWins() {
        var weights = weights(1.0, 0.0, 0.0);
        weights.remove(LANCE);
        weights.remove(SLAM);
        // A steep aim is half buried; flattening buys the rest.
        var aims = TerrainClearance.decide(weights, new TerrainClearance.Patience(),
                attack -> new TerrainClearance.Aimed(-8.0f, 0.95));

        expect("the flattened aim is the one carried to the swing",
                aims != null && Math.abs(aims.get(SWEEP) + 8.0f) < 1.0E-4);
    }

    private static Map<DirectionalAttack, Double> weights(double sweep, double lance, double slam) {
        var weights = new LinkedHashMap<DirectionalAttack, Double>();
        weights.put(SWEEP, sweep);
        weights.put(LANCE, lance);
        weights.put(SLAM, slam);
        return weights;
    }

    private static DirectionalAttack attack(String path, AttackShape shape) {
        return DirectionalAttack.builder(
                        ResourceLocation.fromNamespaceAndPath("terrain_check", path), shape)
                .range(4.0).innerRadius(0.5).verticalExtent(2.0)
                .build();
    }

    private static void expect(String description, boolean condition) {
        if (!condition) {
            failures++;
            System.out.println("  FAIL: " + description);
        }
    }

    private TerrainCheck() {
    }
}
