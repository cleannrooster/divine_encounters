package com.cleannrooster.divineencounters.content.malice.ai;

import com.cleannrooster.divineencounters.combat.AttackDamageScaling;

/// Pure rules for Tether of Malice. Keeping the timing and damage arithmetic here makes the
/// player-facing contract independently testable without constructing a Minecraft level.
public final class TetherRules {
    public static final int STILL_TICKS_TO_BREAK = 4 * 20;
    public static final int REFLECTION_COOLDOWN_TICKS = 20;
    public static final float REFLECTED_ATTACK_DAMAGE = 0.8f;
    public static final int SELF_HITS_TO_BREAK = 5;
    public static final int SELF_HIT_SLOWNESS_TICKS = 6 * 20;

    /// Small enough that ordinary walking always resets the counter, but tolerant of network and
    /// collision jitter while a player is genuinely standing still.
    private static final double POSITION_EPSILON_SQUARED = 0.01 * 0.01;

    private TetherRules() {
    }

    public static int nextStillTicks(int current, double movedSquared) {
        if (movedSquared > POSITION_EPSILON_SQUARED) {
            return 0;
        }
        return Math.min(STILL_TICKS_TO_BREAK, current + 1);
    }

    public static boolean shouldBreakForStillness(int stillTicks) {
        return stillTicks >= STILL_TICKS_TO_BREAK;
    }

    public static float reflectedDamage(double bossAttackDamage) {
        return AttackDamageScaling.fromPercent(
                bossAttackDamage, REFLECTED_ATTACK_DAMAGE * 100.0f);
    }

    /// Minecraft effect amplifiers are zero-based: first reflected hit is Slowness I, fifth is V.
    public static int slownessAmplifier(int selfHits) {
        return Math.max(0, Math.min(SELF_HITS_TO_BREAK, selfHits) - 1);
    }

    public static boolean shouldBreakForSelfHits(int selfHits) {
        return selfHits >= SELF_HITS_TO_BREAK;
    }

    /// Ranged pressure makes the choice sharply more likely; three qualifying hits guarantee that
    /// the next available ability decision is the tether. It still appears occasionally in melee,
    /// so the mechanic is part of the boss rather than a hidden anti-bow exception.
    public static float selectionChance(int rangedPressure) {
        if (rangedPressure >= 3) {
            return 1.0f;
        }
        return rangedPressure <= 0 ? 0.10f : 0.35f + rangedPressure * 0.20f;
    }
}
