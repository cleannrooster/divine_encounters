package com.cleannrooster.divineencounters.blueprint;

import com.cleannrooster.bossblueprint.api.datapack.DatapackAttackDefinition;
import com.cleannrooster.bossblueprint.api.datapack.DatapackAttackExecutions;
import com.cleannrooster.bossblueprint.api.geometry.AttackAnchor;
import com.cleannrooster.divineencounters.DivineEncounters;
import com.cleannrooster.divineencounters.combat.AttackDamage;
import com.cleannrooster.divineencounters.combat.AttackFrame;
import com.cleannrooster.divineencounters.combat.AttackGeometry;
import com.cleannrooster.divineencounters.combat.DirectionalAttack;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec2;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.UUID;

/// Runs one attack at a place, without the boss's own attack runner.
///
/// {@link com.cleannrooster.divineencounters.combat.AttackRunner} enforces one attack at a time,
/// which is exactly right for a creature's own body: two overlapping swings from one pair of arms
/// is the thing that rule exists to stop. It is exactly wrong for something that has already left
/// the creature. A bolt in flight is no longer the boss's arm, and the detonation where it lands
/// must happen whether or not she has started swinging at somebody else in the meantime.
///
/// So this starts a blueprint execution directly. Everything else is the same as an ordinary swing:
/// the same geometry, the same telegraph, the same claim ordering, and this mod's own damage,
/// knockback and target rules applied to each claim.
public final class BlueprintStrike {
    private BlueprintStrike() {
    }

    /// Detonates `attack` at a world position, owned by `owner` but not occupying it.
    ///
    /// @param facing the yaw the strike resolves at. A radial impact does not care, but the frame
    ///               carries it anyway so knockback has a direction to fall back on.
    /// @return the execution handle, or null when there is no server or no blueprint geometry
    public static @Nullable UUID detonate(
            LivingEntity owner,
            DirectionalAttack attack,
            Vec3 position,
            float facing
    ) {
        if (!(owner.level() instanceof ServerLevel level) || level.getServer() == null) {
            return null;
        }
        DatapackAttackDefinition definition = BlueprintAttacks.resolve(attack, owner, true);
        if (definition == null) {
            DivineEncounters.LOGGER.error("No blueprint geometry for attack {}", attack.id());
            return null;
        }
        if (DatapackAttackExecutions.activeCount(level.getServer())
                >= DatapackAttackExecutions.MAX_ACTIVE_EXECUTIONS) {
            return null;
        }

        // The frame the mod's own damage code measures knockback and strike direction from. Built
        // here rather than captured from the owner, because the owner is somewhere else by now.
        AttackFrame frame = new AttackFrame(position, facing, 0.0f, 0.0f, false, owner.getScale());
        return DatapackAttackExecutions.start(
                definition, level, owner, position, new Vec2(0.0f, facing),
                // FIXED_POSITION: the strike belongs to the place the bolt reached, and must not
                // follow the creature that threw it.
                AttackAnchor.FIXED_POSITION,
                victim -> resolve(owner, attack, frame, victim),
                null);
    }

    /// This mod's consequence, applied to a blueprint claim. The same rules a swing uses.
    private static void resolve(
            LivingEntity owner,
            DirectionalAttack attack,
            AttackFrame frame,
            LivingEntity victim
    ) {
        if (victim == owner || !victim.isAlive() || victim.isSpectator()
                || owner.isAlliedTo(victim) || victim.getType() == owner.getType()) {
            return;
        }
        if (victim instanceof Player player && (player.isCreative() || player.isSpectator())) {
            return;
        }
        boolean landed = AttackDamage.hurt(victim, attack.damageSource(owner),
                attack.damage(owner), attack.armorPierce());
        if (!landed) {
            return;
        }
        // A detonation has no direction but outward, which is what knockbackAlignment already says
        // about a radial impact -- so the blend resolves to purely radial on its own.
        AttackDamage.knockback(victim, frame.origin(), frame.forward(),
                attack.knockback(), attack.knockbackVertical(),
                AttackGeometry.strikeDirection(attack, frame, 0.5f),
                AttackGeometry.knockbackAlignment(attack));
    }
}
