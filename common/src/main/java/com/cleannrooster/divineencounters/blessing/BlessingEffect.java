package com.cleannrooster.divineencounters.blessing;

import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;

/** Marker effect whose behavior is driven by {@link DivineBlessings}. */
public final class BlessingEffect extends MobEffect {
    public BlessingEffect(int colour) {
        super(MobEffectCategory.BENEFICIAL, colour);
    }
}
