package com.cleannrooster.divineencounters.content.bolt;

import com.cleannrooster.divineencounters.blueprint.BlueprintStrike;
import com.cleannrooster.divineencounters.combat.AttackRegistry;
import com.cleannrooster.divineencounters.combat.DirectionalAttack;
import com.cleannrooster.divineencounters.particle.TintedParticleOptions;
import com.cleannrooster.divineencounters.registry.ModParticles;
import com.cleannrooster.divineencounters.registry.ModSounds;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.UUID;
import org.jetbrains.annotations.Nullable;

/// A lobbed bolt of divine or malicious force, thrown when a boss cannot reach its target by hand.
///
/// ### Why it arcs
///
/// This exists to answer a player who has backed into a stairwell, a doorway, or the lee of a
/// boulder — the exact places {@link com.cleannrooster.divineencounters.blueprint.TerrainClearance}
/// now teaches the bosses they cannot swing. A bolt fired flat would be stopped by the same wall
/// that stopped the sweep, which would make it no answer at all. So it lobs: it clears low cover,
/// lands where the target is standing, and detonates there.
///
/// The counterplay does not go away, it changes. Turtling stops being free, and *moving* becomes the
/// thing that saves you — the bolt is slow, its arc is legible, and it commits to a landing spot
/// well before it arrives. A player who keeps moving is never hit by one. A player who has decided
/// to stand still behind a rock is exactly who it is for.
///
/// ### What it is made of
///
/// Nothing that needs a model or a texture. The bolt draws itself as its own particle trail, in the
/// boss's own colour, and its detonation is an ordinary registered attack run through
/// {@link BlueprintStrike} at the point of impact — so the explosion inherits the same telegraph,
/// geometry, damage, and knockback rules as everything else either boss does.
public class BoltEntity extends Entity {
    /// The attack detonated on impact, as a registry id so it survives a save without a hard
    /// reference to a definition that only exists once the mod has bootstrapped.
    private static final EntityDataAccessor<String> DATA_BURST =
            SynchedEntityData.defineId(BoltEntity.class, EntityDataSerializers.STRING);
    private static final EntityDataAccessor<Boolean> DATA_MALICIOUS =
            SynchedEntityData.defineId(BoltEntity.class, EntityDataSerializers.BOOLEAN);

    /// Slow on purpose. A bolt that arrives before a player can react is not an answer to turtling,
    /// it is a punishment for having been seen.
    private static final double SPEED = 0.62;
    private static final double GRAVITY = 0.045;
    /// Long enough to cross an arena, short enough that a bolt lost over a cliff stops existing.
    private static final int LIFETIME = 120;

    private int age;
    private @Nullable UUID ownerId;

    public BoltEntity(EntityType<? extends BoltEntity> type, Level level) {
        super(type, level);
        this.noPhysics = true;
    }

    /// Who threw it, resolved lazily. A bolt outliving its thrower still lands and still explodes;
    /// it simply has nobody to attribute the damage to, and quietly does nothing on impact.
    public @Nullable LivingEntity owner() {
        if (this.ownerId == null || !(level() instanceof ServerLevel level)) {
            return null;
        }
        return level.getEntity(this.ownerId) instanceof LivingEntity living ? living : null;
    }

    /// Launches a bolt from `owner` on an arc that lands on `target`.
    ///
    /// The arc is solved rather than guessed: given a fixed speed and gravity, there is a launch
    /// elevation that puts the bolt on the target, and picking the higher of the two solutions is
    /// what makes it clear a wall instead of skimming into one.
    public static void launch(
            ServerLevel level,
            LivingEntity owner,
            Vec3 from,
            Vec3 target,
            DirectionalAttack burst,
            boolean malicious
    ) {
        BoltEntity bolt = new BoltEntity(
                com.cleannrooster.divineencounters.registry.ModEntities.BOLT.get(), level);
        bolt.ownerId = owner.getUUID();
        bolt.setPos(from.x, from.y, from.z);
        bolt.entityData.set(DATA_BURST, burst.id().toString());
        bolt.entityData.set(DATA_MALICIOUS, malicious);
        bolt.setDeltaMovement(arcTo(from, target));
        level.addFreshEntity(bolt);
        level.playSound(null, from.x, from.y, from.z,
                malicious ? ModSounds.MALICE_HORN.get() : ModSounds.VISAGE_WINGS.get(),
                SoundSource.HOSTILE, 1.1f, malicious ? 0.8f : 1.25f);
    }

    /// The launch velocity that puts a bolt on a target under constant gravity.
    ///
    /// Solves the ballistic angle for the fixed speed above and takes the high solution, which is
    /// the one that goes over things. When the target is out of range for any angle — too far for
    /// this speed to reach — it falls back to the flattest shot available, which lands short rather
    /// than firing at nothing.
    private static Vec3 arcTo(Vec3 from, Vec3 target) {
        Vec3 delta = target.subtract(from);
        double horizontal = Math.sqrt(delta.x * delta.x + delta.z * delta.z);
        if (horizontal < 1.0E-4) {
            return new Vec3(0.0, SPEED, 0.0);
        }
        double speedSquared = SPEED * SPEED;
        double discriminant = speedSquared * speedSquared
                - GRAVITY * (GRAVITY * horizontal * horizontal + 2.0 * delta.y * speedSquared);

        double angle;
        if (discriminant < 0.0) {
            // Out of reach at this speed: throw it as far as it will go, at forty-five degrees.
            angle = Math.PI / 4.0;
        } else {
            // The high solution. The low one is a flat shot, which is the thing that hits the wall
            // the player is hiding behind.
            angle = Math.atan((speedSquared + Math.sqrt(discriminant)) / (GRAVITY * horizontal));
        }

        Vec3 flat = new Vec3(delta.x, 0.0, delta.z).normalize();
        return flat.scale(Math.cos(angle) * SPEED).add(0.0, Math.sin(angle) * SPEED, 0.0);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(DATA_BURST, "");
        builder.define(DATA_MALICIOUS, false);
    }

    @Override
    public void tick() {
        super.tick();
        this.age++;
        if (!this.level().isClientSide && this.age > LIFETIME) {
            discard();
            return;
        }

        Vec3 from = position();
        Vec3 to = from.add(getDeltaMovement());
        if (!this.level().isClientSide) {
            Vec3 impact = sweep(from, to);
            if (impact != null) {
                detonate(impact);
                return;
            }
        }

        setPos(to.x, to.y, to.z);
        setDeltaMovement(getDeltaMovement().subtract(0.0, GRAVITY, 0.0));
        trail();
    }

    /// Where this tick's travel is stopped, or null when it reaches the end of it.
    ///
    /// Swept rather than sampled at each end: a bolt moving most of a block a tick would otherwise
    /// pass through a one-block wall on the tick it arrives, which is precisely the wall a player
    /// is standing behind.
    private @Nullable Vec3 sweep(Vec3 from, Vec3 to) {
        BlockHitResult block = this.level().clip(new ClipContext(
                from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this));

        Vec3 limit = block.getType() == HitResult.Type.MISS ? to : block.getLocation();
        LivingEntity owner = owner();
        AABB swept = getBoundingBox().expandTowards(limit.subtract(from)).inflate(0.35);

        Vec3 closest = null;
        double nearest = Double.MAX_VALUE;
        for (Entity candidate : this.level().getEntities(this, swept,
                other -> other instanceof LivingEntity && other.isAlive() && other != owner
                        && !other.isSpectator())) {
            // Allies of the thrower are scenery to it, exactly as they are to its melee.
            if (owner != null && owner.isAlliedTo(candidate)) {
                continue;
            }
            var clip = candidate.getBoundingBox().inflate(0.3).clip(from, limit);
            if (clip.isEmpty()) {
                continue;
            }
            double distance = from.distanceToSqr(clip.get());
            if (distance < nearest) {
                nearest = distance;
                closest = clip.get();
            }
        }
        if (closest != null) {
            return closest;
        }
        return block.getType() == HitResult.Type.MISS ? null : block.getLocation();
    }

    /// The bolt's own light, in whichever colour threw it. This is the entire visual: no model, no
    /// texture, nothing to author.
    private void trail() {
        if (!(this.level() instanceof ServerLevel level)) {
            return;
        }
        ParticleOptions particle = particle(0.16f);
        for (int index = 0; index < 3; index++) {
            Vec3 offset = getDeltaMovement().scale(-index / 3.0);
            level.sendParticles(particle,
                    getX() + offset.x, getY() + offset.y, getZ() + offset.z,
                    1, 0.06, 0.06, 0.06, 0.0);
        }
    }

    private ParticleOptions particle(float scale) {
        boolean malicious = this.entityData.get(DATA_MALICIOUS);
        return malicious
                ? new TintedParticleOptions(ModParticles.MALICE_MOTE.get(), 0.62f, 0.30f, 0.82f, scale)
                : new TintedParticleOptions(ModParticles.DIVINE_SPARK.get(), 1.0f, 0.92f, 0.62f, scale);
    }

    private void detonate(Vec3 at) {
        if (!(this.level() instanceof ServerLevel level)) {
            return;
        }
        boolean malicious = this.entityData.get(DATA_MALICIOUS);
        level.sendParticles(particle(0.34f), at.x, at.y, at.z, 26, 0.9, 0.7, 0.9, 0.02);
        level.playSound(null, at.x, at.y, at.z,
                malicious ? ModSounds.SPITE_WEIGHT.get() : ModSounds.IMPACT_WEIGHT.get(),
                SoundSource.HOSTILE, 1.3f, malicious ? 0.85f : 1.05f);

        DirectionalAttack burst = burst();
        LivingEntity owner = owner();
        if (burst != null && owner != null) {
            // The detonation is an ordinary registered attack, run where the bolt reached rather
            // than where the boss is standing. It carries its own telegraph and its own claim.
            BlueprintStrike.detonate(owner, burst, at, getYRot());
        }
        discard();
    }

    private @Nullable DirectionalAttack burst() {
        String id = this.entityData.get(DATA_BURST);
        if (id.isEmpty()) {
            return null;
        }
        ResourceLocation parsed = ResourceLocation.tryParse(id);
        return parsed == null ? null : AttackRegistry.get(parsed);
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        this.entityData.set(DATA_BURST, tag.getString("Burst"));
        this.entityData.set(DATA_MALICIOUS, tag.getBoolean("Malicious"));
        this.age = tag.getInt("Age");
        this.ownerId = tag.hasUUID("Owner") ? tag.getUUID("Owner") : null;
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        tag.putString("Burst", this.entityData.get(DATA_BURST));
        tag.putBoolean("Malicious", this.entityData.get(DATA_MALICIOUS));
        tag.putInt("Age", this.age);
        if (this.ownerId != null) {
            tag.putUUID("Owner", this.ownerId);
        }
    }

    /// Nothing may push a bolt off its arc, including the shove of a nearby explosion.
    @Override
    public boolean isPickable() {
        return false;
    }
}
