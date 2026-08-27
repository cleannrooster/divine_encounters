package com.cleannrooster.divineencounters.combat;

import com.cleannrooster.bossblueprint.api.datapack.DatapackAttackDefinition;
import com.cleannrooster.bossblueprint.api.datapack.DatapackAttackExecutions;
import com.cleannrooster.bossblueprint.api.geometry.AttackAnchor;
import com.cleannrooster.divineencounters.DivineEncounters;
import com.cleannrooster.divineencounters.blueprint.BlueprintAttacks;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec2;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.UUID;
import java.util.function.Predicate;

/// One running swing. Server-side only.
///
/// A boss's AI decides *which* attack and *when*. Everything after that is here, and it is split in
/// two along a line worth stating outright:
///
/// **Boss Blueprint API owns the attack's space.** The moment a swing commits, this class hands the
/// resolved geometry to `DatapackAttackExecutions` and the API owns the danger volume, the wind-up
/// telegraph, the slash, and which victims are claimed in what order. There is no second hit test
/// here to disagree with the one the player is looking at — the drawn shape and the dangerous shape
/// are the same object, on the API's side of the line, which is the property the whole thing exists
/// for.
///
/// **This class owns what happens to a victim, and to the attacker.** Phase timing for sounds and
/// animation, the advance and the lift, the tracking clamp, damage, armour pierce, directional
/// knockback, the impact cue, the room's reaction, and the definition's lifecycle hooks. None of
/// that is the API's business and none of it moved.
///
/// ### The two clocks
///
/// The phase machine below still runs, because sounds, animation and motion need it a tick earlier
/// than the API's own clock could deliver it: the mod ticks inside the entity's AI step, the API at
/// the end of the server tick. Both are driven from the same authored `AttackTiming`, so they cannot
/// drift — the swing cue leads first contact by one tick, which is the direction that sounds right
/// anyway.
public final class AttackExecution {
    private final DirectionalAttack definition;
    private final LivingEntity attacker;
    private final Predicate<LivingEntity> targetFilter;
    private final boolean positional;
    private AttackFrame frame;

    private AttackPhase phase = AttackPhase.WINDUP;
    private int phaseTick;
    private int totalTick;

    /// Handle on the blueprint execution, for cancelling it when this one is cut short.
    private @Nullable UUID blueprint;
    private int hitCount;
    private @Nullable Vec3 previousOrigin;
    private boolean impactSoundPlayed;

    AttackExecution(DirectionalAttack definition, LivingEntity attacker, AttackFrame frame,
                    Predicate<LivingEntity> targetFilter, boolean positional) {
        this.definition = definition;
        this.attacker = attacker;
        this.frame = frame;
        this.targetFilter = targetFilter;
        this.positional = positional;
    }

    // --- accessors -------------------------------------------------------------------------------

    public DirectionalAttack definition() {
        return this.definition;
    }

    public LivingEntity attacker() {
        return this.attacker;
    }

    public AttackFrame frame() {
        return this.frame;
    }

    public AttackPhase phase() {
        return this.phase;
    }

    public int phaseTick() {
        return this.phaseTick;
    }

    public boolean isFinished() {
        return this.phase == AttackPhase.FINISHED;
    }

    /// Number of entities damaged so far — handy for hooks that care whether an attack whiffed.
    public int hitCount() {
        return this.hitCount;
    }

    /// How far the swing has travelled, 0-1. Zero during windup, 1 once the active window closes.
    public float progress() {
        return switch (this.phase) {
            case WINDUP -> 0.0f;
            case ACTIVE -> this.definition.activeTicks() <= 0
                    ? 1.0f
                    : Math.min(1.0f, (float) this.phaseTick / this.definition.activeTicks());
            case RECOVERY, FINISHED -> 1.0f;
        };
    }

    /// Turn rate cap the attacker should honour right now. The AI reads this instead of deciding for
    /// itself when a move is committed, so "you can dodge this" is a property of the attack definition.
    public TrackingMode tracking() {
        return switch (this.phase) {
            case WINDUP -> this.definition.windupTracking();
            case ACTIVE -> this.definition.activeTracking();
            case RECOVERY, FINISHED -> TrackingMode.MINIMAL;
        };
    }

    /// Velocity the attack wants to contribute this tick — the lunge on a thrust, the hop before a
    /// descending cut. The owning controller folds this into its own steering.
    public Vec3 motionThisTick() {
        return switch (this.phase) {
            case WINDUP -> this.definition.advanceLift() == 0.0 || this.definition.windupTicks() <= 0
                    ? Vec3.ZERO
                    : new Vec3(0.0, this.definition.advanceLift() / this.definition.windupTicks(), 0.0);
            case ACTIVE -> this.definition.advanceDistance() == 0.0 || this.definition.activeTicks() <= 0
                    ? Vec3.ZERO
                    : this.frame.forward().multiply(1.0, 0.0, 1.0).normalize()
                    .scale(this.definition.advanceDistance() / this.definition.activeTicks());
            case RECOVERY, FINISHED -> Vec3.ZERO;
        };
    }

    // --- lifecycle -------------------------------------------------------------------------------

    void begin() {
        this.definition.sounds().play(this.attacker.level(), this.frame.origin(),
                this.definition.sounds().windup(), this.attacker);
        this.definition.hooks().fireStart(this);
        startBlueprint();
    }

    /// Hands the attack to Boss Blueprint API, from the frame this swing committed at.
    ///
    /// Started here rather than at the first dangerous tick because the telegraph is half the
    /// attack: the API draws its wind-up cage from the same volume it will claim with, and a
    /// telegraph that appeared at the moment of the swing would be telling the player something
    /// they can no longer act on.
    private void startBlueprint() {
        if (!(this.attacker.level() instanceof ServerLevel level) || level.getServer() == null) {
            return;
        }
        DatapackAttackDefinition resolved =
                BlueprintAttacks.resolve(this.definition, this.attacker, this.positional);
        if (resolved == null) {
            // Every registered attack has blueprint geometry; a missing one is a bug in the
            // template table rather than a state to limp along in. Say so once and swing harmlessly
            // rather than throwing from inside an entity tick.
            DivineEncounters.LOGGER.error("No blueprint geometry for attack {}", this.definition.id());
            return;
        }
        // start() throws when the server's execution budget is exhausted, and this is inside an
        // entity tick. A swing that cannot be registered is better than a crashed tick.
        if (DatapackAttackExecutions.activeCount(level.getServer())
                >= DatapackAttackExecutions.MAX_ACTIVE_EXECUTIONS) {
            return;
        }

        // A charge carries its volume; everything else commits where it was thrown. FROZEN_AT_COMMIT
        // is the mode that matches this mod: the origin is derived from the creature's body, once,
        // and then held while she advances into her own swing.
        AttackAnchor anchor = this.definition.shape().followsAttacker()
                ? AttackAnchor.FOLLOW_OWNER
                : this.positional ? AttackAnchor.FIXED_POSITION : AttackAnchor.FROZEN_AT_COMMIT;
        // Vec2 carries pitch in x and yaw in y. The frame already has the swing's yaw and pitch
        // offsets folded in, which is how Raking Backhand's 150 degrees arrive.
        Vec2 rotation = new Vec2(this.frame.pitch(), this.frame.yaw());
        Vec3 position = this.positional ? this.frame.origin() : this.attacker.position();

        this.blueprint = DatapackAttackExecutions.start(
                resolved, level, this.attacker, position, rotation, anchor, this::strike, null);
    }

    /// Ends the blueprint execution early.
    ///
    /// The one thing a staggered boss must not do is leave its danger window running under an
    /// animation that already stopped.
    void abort() {
        if (this.blueprint != null && this.attacker.level() instanceof ServerLevel level
                && level.getServer() != null) {
            DatapackAttackExecutions.cancel(level.getServer(), this.blueprint);
        }
        this.blueprint = null;
    }

    /// Advance one server tick. Returns false once the execution is done and can be dropped.
    boolean tick() {
        if (this.phase == AttackPhase.FINISHED) {
            return false;
        }
        this.totalTick++;

        // A travelling attack re-anchors to the attacker each tick. The blueprint execution does
        // its own following; this copy is what knockback, sounds and the room's reaction are
        // measured from, so it has to keep up with her.
        if (this.definition.shape().followsAttacker()) {
            this.previousOrigin = this.frame.origin();
            this.frame = this.frame.withOrigin(this.attacker.position()
                    .add(0.0, this.definition.offsetVertical(), 0.0));
        }

        // Each phase counts its ticks first, then acts, so a phase declared as N ticks lasts exactly N
        // ticks and an attack with a zero-length phase skips it entirely rather than costing a tick.
        switch (this.phase) {
            case WINDUP -> {
                this.phaseTick++;
                if (this.phaseTick >= this.definition.windupTicks()) {
                    enterActive();
                }
            }
            case ACTIVE -> {
                this.phaseTick++;
                if (this.phaseTick >= this.definition.activeTicks()) {
                    enterRecovery();
                }
            }
            case RECOVERY -> {
                this.phaseTick++;
                if (this.phaseTick >= this.definition.recoveryTicks()) {
                    this.phase = AttackPhase.FINISHED;
                    this.definition.hooks().fireFinish(this);
                    return false;
                }
            }
            case FINISHED -> {
                return false;
            }
        }
        return true;
    }

    private void enterActive() {
        this.phase = AttackPhase.ACTIVE;
        this.phaseTick = 0;
        this.previousOrigin = this.frame.origin();

        this.definition.sounds().play(this.attacker.level(), this.frame.origin(),
                this.definition.sounds().swingStart(), this.attacker);
        // The low layer lands with the swing, not with the telegraph — the windup is tension, the
        // release is where the weight belongs.
        this.definition.sounds().playWeight(this.attacker.level(), this.frame.origin());

        // The room reacts. Once per swing, on the first damaging tick — see ForceFeedback for why it
        // is ground dust rather than anything the boss owns.
        if (this.attacker.level() instanceof ServerLevel serverLevel) {
            ForceFeedback.displace(serverLevel, this.definition, this.attacker, this.frame.origin(),
                    AttackGeometry.strikeDirection(this.definition, this.frame, 0.5f));
        }

        this.definition.hooks().fireActiveStart(this);
    }

    private void enterRecovery() {
        this.phase = AttackPhase.RECOVERY;
        this.phaseTick = 0;
        this.definition.sounds().play(this.attacker.level(), this.frame.origin(),
                this.definition.sounds().recovery(), this.attacker);
        this.definition.hooks().fireActiveEnd(this);
    }

    // --- damage ----------------------------------------------------------------------------------

    /// What a blueprint claim means here.
    ///
    /// The API has already guaranteed the victim is alive and is not the attacker, and has already
    /// applied the attack's repeat rule. What it deliberately leaves alone is who counts as a
    /// target, which is a question about this mod's factions rather than about geometry.
    private void strike(LivingEntity victim) {
        if (!isValidTarget(victim)) {
            return;
        }
        this.hitCount++;
        strikeResolved(victim);
    }

    /// Whether this attack is allowed to touch a candidate at all.
    ///
    /// Faction, spectator status and whatever else the consuming boss cares about stay here,
    /// deliberately: the API has no way to know that a Visage does not cleave its own kind, and it
    /// does not pretend to.
    private boolean isValidTarget(LivingEntity candidate) {
        return candidate != this.attacker
                && candidate.isAlive()
                && !candidate.isSpectator()
                && !this.attacker.isAlliedTo(candidate)
                && this.targetFilter.test(candidate);
    }

    private void strikeResolved(LivingEntity victim) {
        var source = this.definition.damageSource(this.attacker);
        var landed = AttackDamage.hurt(victim, source, this.definition.damage(this.attacker),
                this.definition.armorPierce());
        if (!landed) {
            return;
        }
        // Knockback follows the strike, not just the geometry between the two bodies. See
        // AttackGeometry#knockbackAlignment for why the blend is a property of the shape.
        AttackDamage.knockback(victim, this.frame.origin(), this.frame.forward(),
                this.definition.knockback(), this.definition.knockbackVertical(),
                AttackGeometry.strikeDirection(this.definition, this.frame, progress()),
                AttackGeometry.knockbackAlignment(this.definition));

        if (!this.impactSoundPlayed) {
            this.impactSoundPlayed = true;
            this.definition.sounds().play(this.attacker.level(), victim.position(),
                    this.definition.sounds().impact(), this.attacker);
            this.definition.sounds().playWeight(this.attacker.level(), victim.position());
        }
        this.definition.hooks().fireHit(this, victim);
    }
}
