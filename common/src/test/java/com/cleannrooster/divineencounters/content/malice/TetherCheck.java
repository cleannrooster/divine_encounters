package com.cleannrooster.divineencounters.content.malice;

import com.cleannrooster.divineencounters.content.malice.ai.TetherRules;

/// Standalone verification for Tether of Malice's player-facing timing and damage contract.
public final class TetherCheck {
    private static int failures;

    public static void main(String[] args) {
        var still = 0;
        for (var tick = 0; tick < 79; tick++) {
            still = TetherRules.nextStillTicks(still, 0.0);
        }
        expect("79 stationary ticks do not break the tether",
                !TetherRules.shouldBreakForStillness(still));
        still = TetherRules.nextStillTicks(still, 0.0);
        expect("exactly four seconds stationary breaks the tether",
                TetherRules.shouldBreakForStillness(still));
        expect("real movement resets the stationary counter",
                TetherRules.nextStillTicks(70, 0.01) == 0);
        expect("reflection is 80% of boss attack damage",
                Math.abs(TetherRules.reflectedDamage(8.0) - 6.4f) < 0.0001f);
        expect("reflection cooldown is exactly one second",
                TetherRules.REFLECTION_COOLDOWN_TICKS == 20);
        for (var hit = 1; hit <= 5; hit++) {
            expect("self-hit " + hit + " applies Slowness " + hit,
                    TetherRules.slownessAmplifier(hit) == hit - 1);
        }
        expect("four reflected self-hits keep the tether",
                !TetherRules.shouldBreakForSelfHits(4));
        expect("the fifth reflected self-hit breaks the tether",
                TetherRules.shouldBreakForSelfHits(5));
        expect("three ranged hits guarantee tether preference",
                TetherRules.selectionChance(3) == 1.0f);
        expect("tether remains possible without ranged pressure",
                TetherRules.selectionChance(0) > 0.0f);

        System.out.println(failures == 0 ? "ALL TETHER CHECKS PASSED" : failures + " CHECK(S) FAILED");
        if (failures > 0) {
            System.exit(1);
        }
    }

    private static void expect(String name, boolean condition) {
        if (!condition) {
            failures++;
            System.err.println("FAILED: " + name);
        }
    }
}
