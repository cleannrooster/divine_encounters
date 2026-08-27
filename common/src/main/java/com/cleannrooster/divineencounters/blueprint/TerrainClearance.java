package com.cleannrooster.divineencounters.blueprint;

import com.cleannrooster.bossblueprint.api.datapack.AttackClearance;
import com.cleannrooster.bossblueprint.api.datapack.DatapackAttackDefinition;
import com.cleannrooster.bossblueprint.api.geometry.ObstructionProbe;
import com.cleannrooster.divineencounters.combat.AttackAim;
import com.cleannrooster.divineencounters.combat.DirectionalAttack;
import com.cleannrooster.divineencounters.content.malice.MalicePhasing;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec2;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Function;

/// Lets a boss look before it swings.
///
/// A swing buried in a hillside is a lie the fight tells twice: the telegraph promises six blocks of
/// reach through solid rock, and the creature throwing it reads as clumsy rather than dangerous.
/// Both bosses now ask, before committing, how much of each candidate attack would land in open air
/// — and prefer the ones that fit, at an aim that does not drive the blade into the floor.
///
/// The consequence is the point. A player who backs into a stairwell, a doorway, or the lee of a
/// boulder is standing somewhere a two-handed cleave genuinely does not work, and the fight admits
/// it: fewer attacks are offered, the ones that are offered are the small ones, and if nothing fits
/// the boss goes looking for ground where something does. That is counterplay made out of terrain
/// rather than out of a stat.
///
/// ### What it will not do
///
/// It will not let a player deny the fight forever. Terrain may refuse a boss {@link #PATIENCE}
/// decisions in a row; after that it throws whatever fits best, however badly. A boss that can be
/// paced indefinitely in a corner is a worse outcome than one that occasionally clips a wall.
public final class TerrainClearance {
    private TerrainClearance() {
    }

    /// Below this share of open volume, an attack is a bad idea rather than a cramped one.
    ///
    /// Above "brushing a wall" and below "swinging into a hillside": a sweep loses roughly a third
    /// of itself to one block pillar standing inside its arc, and that should not stop it.
    public static final double USABLE = 0.55;

    /// Below this an attack is not offered at all, unless it is the only thing left and the boss
    /// has run out of patience. Something has to be throwable; it should not be a swing that is
    /// four fifths underground.
    private static final double UNUSABLE = 0.2;

    /// Decisions terrain may refuse before the boss stops asking and swings anyway.
    public static final int PATIENCE = 3;

    /// How sharply clearance biases the choice. Cubed, so an attack that is 80% clear keeps half
    /// its weight and one that is 50% clear keeps an eighth — a strong preference, not a veto.
    private static final double BIAS_EXPONENT = 3.0;

    /// Aims to try, as fractions of the aim the boss wanted.
    ///
    /// This is the "stop aiming down into the floor" lever, and it needs no notion of a floor: a
    /// swing driven at somebody below simply measures worse than the shallow one and loses. Ordered
    /// from the desired aim outward, and ties keep the earlier entry, so a boss flattens its swing
    /// only as far as the ground actually requires.
    private static final float[] AIM_FRACTIONS = {1.0f, 0.65f, 0.35f, 0.0f};

    /// How many decisions in a row terrain has refused, for one boss.
    ///
    /// Held by the controller rather than statically: two bosses in one world are having two
    /// separate arguments with the terrain.
    public static final class Patience {
        private int refusals;

        /// Records a refusal. Returns true while the boss should keep looking rather than swing.
        public boolean refuse() {
            this.refusals++;
            return this.refusals <= PATIENCE;
        }

        public void satisfied() {
            this.refusals = 0;
        }

        public int refusals() {
            return this.refusals;
        }
    }

    /// The aim an attack should commit at, and how much of it lands in open air.
    public record Aimed(float pitch, double clearance) {
    }

    /// Reweights a candidate set by clearance, and reports the aim each survivor wants.
    ///
    /// Called between the history penalty and the weighted pick — the one place both controllers
    /// already agree on. The weights map is rewritten in place.
    ///
    /// @return the pitch each offered attack should commit at, or null when terrain refused
    ///         everything and the boss still has patience to go and find better ground
    public static @Nullable Map<DirectionalAttack, Float> narrow(
            LivingEntity attacker,
            Map<DirectionalAttack, Double> weights,
            Patience patience
    ) {
        if (weights.isEmpty() || !(attacker.level() instanceof ServerLevel level)) {
            return Map.of();
        }
        ObstructionProbe probe = probe(level);
        float desired = attacker instanceof AttackAim.Aiming aiming ? aiming.attackPitch() : 0.0f;
        return decide(weights, patience, attack -> bestAim(attacker, attack, desired, probe));
    }

    /**
     * The decision itself, with the world reduced to a function.
     *
     * <p>Split out for the same reason `SurfaceFillPropagation` is world-free: what a boss does with
     * a set of measurements is arithmetic and a policy, and both are worth checking without standing
     * up a level to check them in. `terrainCheck` drives this directly.
     */
    public static @Nullable Map<DirectionalAttack, Float> decide(
            Map<DirectionalAttack, Double> weights,
            Patience patience,
            Function<DirectionalAttack, Aimed> measure
    ) {
        Map<DirectionalAttack, Float> aims = new LinkedHashMap<>();
        Map<DirectionalAttack, Double> offered = new LinkedHashMap<>();
        DirectionalAttack leastBad = null;
        float leastBadPitch = 0.0f;
        double best = 0.0;

        for (var entry : Map.copyOf(weights).entrySet()) {
            Aimed aimed = measure.apply(entry.getKey());
            if (aimed.clearance() > best) {
                best = aimed.clearance();
                leastBad = entry.getKey();
                leastBadPitch = aimed.pitch();
            }
            if (aimed.clearance() < UNUSABLE) {
                continue;
            }
            aims.put(entry.getKey(), aimed.pitch());
            offered.put(entry.getKey(),
                    entry.getValue() * Math.pow(aimed.clearance(), BIAS_EXPONENT));
        }

        if (best < USABLE) {
            if (patience.refuse()) {
                // Nothing fits and there is still patience: the controller does nothing this cycle,
                // which for both bosses means the movement it was already going to do -- a
                // reposition arc for War, the stalking circle for Malice.
                return null;
            }
            // Out of patience. Throw the best-fitting thing there is, however poor, so a player in
            // a corner cannot pace the fight forever.
            patience.satisfied();
            weights.clear();
            if (leastBad == null) {
                return Map.of();
            }
            weights.put(leastBad, 1.0);
            return Map.of(leastBad, leastBadPitch);
        }

        patience.satisfied();
        weights.clear();
        weights.putAll(offered);
        return aims;
    }

    /// The best aim for one attack: the least flattening that buys the most open air.
    ///
    /// A radial impact has no aim to flatten — `AttackAim` deliberately never tilts one, because a
    /// shockwave lifted off the floor buries half its ring and raises the other half — so it is
    /// measured once, at level.
    public static Aimed bestAim(
            LivingEntity attacker,
            DirectionalAttack attack,
            float desiredPitch,
            ObstructionProbe probe
    ) {
        // A charge is a movement that carries a volume, and where it may go is its own pathing's
        // problem. Measuring the box it starts in says nothing about the ground it will cross.
        if (attack.shape().followsAttacker()) {
            return new Aimed(desiredPitch, 1.0);
        }
        DatapackAttackDefinition definition = BlueprintAttacks.resolve(attack, attacker, false);
        if (definition == null) {
            return new Aimed(desiredPitch, 1.0);
        }

        float yaw = Mth.wrapDegrees(attacker.getYRot() + attack.swing().yawOffset());
        boolean tilts = AttackAim.appliesTo(attack);
        float[] fractions = tilts ? AIM_FRACTIONS : new float[]{0.0f};

        float bestPitch = tilts ? desiredPitch : 0.0f;
        double bestClearance = -1.0;
        for (float fraction : fractions) {
            float aim = tilts ? desiredPitch * fraction : 0.0f;
            Vec2 rotation = new Vec2(
                    Mth.wrapDegrees(aim + attack.swing().pitchOffset()), yaw);
            Vec3 anchor = AttackClearance.anchor(definition, attacker, rotation);
            double clearance = AttackClearance
                    .measure(definition, anchor, rotation, probe).clearFraction();
            // Strictly better only, so a tie keeps the earlier and steeper aim: the boss gives up
            // exactly as much of its swing as the ground charges it and no more.
            if (clearance > bestClearance) {
                bestClearance = clearance;
                bestPitch = aim;
            }
        }
        return new Aimed(bestPitch, Math.max(0.0, bestClearance));
    }

    /// A probe over one server level, memoised for the length of one decision.
    ///
    /// A decision samples every candidate attack at every candidate aim — a few thousand positions,
    /// most of them inside the same handful of blocks. Caching by block position turns that into a
    /// few dozen real lookups.
    ///
    /// What counts as an obstruction is {@link MalicePhasing}'s answer, for both bosses: a blade
    /// that passes through leaves should not be stopped by them either, and the tags deciding what
    /// a Visage may manifest inside already say which blocks are scenery and which are structure.
    public static ObstructionProbe probe(ServerLevel level) {
        Map<Long, Boolean> cache = new HashMap<>();
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        return (x, y, z) -> {
            cursor.set(Mth.floor(x), Mth.floor(y), Mth.floor(z));
            return cache.computeIfAbsent(cursor.asLong(), key -> {
                BlockPos pos = BlockPos.of(key);
                return MalicePhasing.blocksManifestation(level, pos, level.getBlockState(pos));
            });
        };
    }
}
