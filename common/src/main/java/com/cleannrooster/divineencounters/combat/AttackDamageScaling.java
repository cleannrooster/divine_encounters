package com.cleannrooster.divineencounters.combat;

/// Shared percentage arithmetic for boss abilities. A value of 100 always means one current
/// ATTACK_DAMAGE attribute, regardless of how that attribute was changed by config or modifiers.
public final class AttackDamageScaling {
    private AttackDamageScaling() {
    }

    public static float fromPercent(double attackDamage, float percent) {
        return Math.max(0.0f, (float) attackDamage * Math.max(0.0f, percent) / 100.0f);
    }

    public static float percentFromLegacyFlat(double flatDamage, double formerBaseAttackDamage) {
        if (formerBaseAttackDamage <= 0.0) {
            return 0.0f;
        }
        return Math.max(0.0f, (float) (flatDamage / formerBaseAttackDamage * 100.0));
    }
}
