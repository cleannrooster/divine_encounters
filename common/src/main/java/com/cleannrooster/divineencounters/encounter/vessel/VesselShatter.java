package com.cleannrooster.divineencounters.encounter.vessel;

import com.cleannrooster.divineencounters.DivineEncounters;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/// Turning a broken pot into a boss.
///
/// Deliberately not part of the {@link com.cleannrooster.divineencounters.encounter.ArenaEncounter}
/// lifecycle. That lifecycle exists to *build* an arena and take it down again; these arenas were
/// placed by worldgen and are meant to stay, so running them through manifestation and retraction
/// would end with the encounter dismantling a permanent structure. What a vessel needs is the last
/// two steps only — spawn, and hand the boss a target.
public final class VesselShatter {
    /// How far to look for whoever is responsible. Wide enough to cover an arrow shot from the rim
    /// of the arena, or a creeper set off from cover.
    private static final double WITNESS_RADIUS = 48.0;
    /// Distances tried for a GROUND_NEARBY arrival, nearest first.
    private static final double[] GROUND_RADII = {3.5, 5.0, 7.0};
    private static final int GROUND_ANGLES = 8;
    /// How far the arrival announcement carries.
    private static final double ANNOUNCE_RADIUS = 64.0;

    private VesselShatter() {
    }

    /// Called from the block the moment it stops existing, whatever removed it.
    ///
    /// The player is found rather than passed in on purpose: a vessel can be destroyed by an arrow,
    /// a creeper, a falling anvil or a piston, and in every one of those cases there is still
    /// someone the boss should be looking at. Taking the breaker as an argument would only work for
    /// the one case where a player was swinging at it.
    public static void shatter(ServerLevel level, BlockPos pos, VesselSummon summon) {
        var centre = Vec3.atCenterOf(pos);
        playShatter(level, summon, centre);

        var type = summon.boss().get();
        if (alreadyPresent(level, type, centre, summon.guardRadius())) {
            // Two of a boss whose whole design is "there is one of these and it is hunting you"
            // would be worse than none. Reachable when an arena is rebuilt over an existing vessel,
            // or when someone breaks a second vessel mid-fight.
            DivineEncounters.LOGGER.debug("Vessel {} shattered at {} but its boss is already abroad",
                    summon.id(), pos);
            return;
        }

        var witness = level.getNearestPlayer(centre.x, centre.y, centre.z, WITNESS_RADIUS, false);
        var spawn = resolveArrival(level, type, pos, summon.arrival());
        var boss = type.create(level);
        if (boss == null) {
            DivineEncounters.LOGGER.warn("Vessel {} could not create {}", summon.id(),
                    EntityType.getKey(type));
            return;
        }

        var yaw = witness != null
                ? (float) Math.toDegrees(Math.atan2(witness.getZ() - spawn.z, witness.getX() - spawn.x)) - 90.0f
                : level.getRandom().nextFloat() * 360.0f;
        boss.moveTo(spawn.x, spawn.y, spawn.z, yaw, 0.0f);
        boss.finalizeSpawn(level, level.getCurrentDifficultyAt(BlockPos.containing(spawn)),
                MobSpawnType.EVENT, null);
        level.addFreshEntity(boss);
        if (witness != null) {
            boss.setTarget(witness);
        }
        announce(level, centre, summon);
    }

    private static void playShatter(ServerLevel level, VesselSummon summon, Vec3 centre) {
        level.playSound(null, centre.x, centre.y, centre.z, summon.shatterSound().get(),
                SoundSource.BLOCKS, 2.5f, 0.7f);
        level.sendParticles(summon.shatterCue(), centre.x, centre.y, centre.z, 60,
                0.4, 0.5, 0.4, 0.18);
    }

    private static boolean alreadyPresent(ServerLevel level, EntityType<? extends Mob> type,
                                         Vec3 centre, double radius) {
        var box = new AABB(centre, centre).inflate(radius);
        return !level.getEntities(type, box, entity -> entity.isAlive()).isEmpty();
    }

    /// Pick somewhere the boss physically fits. Falls back to the vessel's own position, which is
    /// guaranteed clear — whatever was standing there has just been broken.
    private static Vec3 resolveArrival(ServerLevel level, EntityType<? extends Mob> type,
                                      BlockPos pos, VesselSummon.Arrival arrival) {
        for (var candidate : candidates(level, pos, arrival)) {
            if (level.noCollision(type.getDimensions().makeBoundingBox(candidate))) {
                return candidate;
            }
        }
        return Vec3.atBottomCenterOf(pos);
    }

    private static List<Vec3> candidates(ServerLevel level, BlockPos pos,
                                        VesselSummon.Arrival arrival) {
        var out = new ArrayList<Vec3>();
        if (arrival == VesselSummon.Arrival.HOVER_ABOVE) {
            for (var lift = 2; lift <= 6; lift++) {
                out.add(Vec3.atBottomCenterOf(pos.above(lift)));
            }
            return out;
        }
        // Ground arrivals sample rings around the vessel, snapped to the surface. Same idea as
        // RingCandidateSource, and for the same reason: a ground predator has to arrive standing on
        // something. The angle offset is randomised so a dead tree does not always deliver Malice
        // from due east.
        var spin = level.getRandom().nextDouble() * Math.PI * 2.0;
        for (var radius : GROUND_RADII) {
            for (var i = 0; i < GROUND_ANGLES; i++) {
                var angle = spin + (Math.PI * 2.0 * i) / GROUND_ANGLES;
                var x = pos.getX() + 0.5 + Math.cos(angle) * radius;
                var z = pos.getZ() + 0.5 + Math.sin(angle) * radius;
                var surface = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                        (int) Math.floor(x), (int) Math.floor(z));
                out.add(new Vec3(x, surface, z));
            }
        }
        return out;
    }

    private static void announce(ServerLevel level, Vec3 centre, VesselSummon summon) {
        var message = Component.translatable(summon.shatterKey());
        for (var player : level.players()) {
            if (player.distanceToSqr(centre) <= ANNOUNCE_RADIUS * ANNOUNCE_RADIUS) {
                player.displayClientMessage(message, true);
            }
        }
    }

    /// The empty-handed touch on an intact vessel. No mechanical effect at all, by design: it
    /// exists so that "this pot is the trigger" is something a player can find out before they
    /// break it, rather than only afterwards.
    public static void probe(ServerLevel level, BlockPos pos, VesselSummon summon,
                            @Nullable Player player) {
        level.playSound(null, pos, summon.probeSound().get(), SoundSource.BLOCKS, 0.8f, 0.5f);
        level.sendParticles(summon.idleCue(), pos.getX() + 0.5, pos.getY() + 0.9,
                pos.getZ() + 0.5, 12, 0.2, 0.2, 0.2, 0.01);
        if (player != null) {
            player.displayClientMessage(Component.translatable(summon.probeKey()), true);
        }
    }
}
