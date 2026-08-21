package com.cleannrooster.divineencounters.blessing;

import com.cleannrooster.divineencounters.registry.ModEffects;
import dev.architectury.event.EventResult;
import dev.architectury.event.events.common.EntityEvent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;

/** Dormant blessings granted by the two reconstructed instruments. */
public final class DivineBlessings {
    public static final int WARPATH_TICKS = 15 * 20;
    public static final int WARPATH_KILL_BONUS = 3 * 20;
    public static final int WARPATH_MAX_TICKS = 30 * 20;

    private DivineBlessings() {}

    /** Value comparison survives the registry-holder reconstruction performed by effect syncing. */
    public static boolean hasUnseenMalice(LivingEntity entity) {
        return entity.getActiveEffects().stream()
                .anyMatch(instance -> instance.getEffect().value() == ModEffects.UNSEEN_MALICE.get());
    }

    public static void register() {
        EntityEvent.LIVING_HURT.register((victim, source, amount) -> {
            if (source.getEntity() instanceof ServerPlayer attacker) {
                onHostileAction(attacker);
            }
            return EventResult.pass();
        });
        EntityEvent.LIVING_DEATH.register((victim, source) -> {
            if (source.getEntity() instanceof ServerPlayer killer) {
                extendWarpath(killer);
            }
            return EventResult.pass();
        });
    }

    public static void grantUnseenMalice(ServerPlayer player) {
        player.addEffect(new MobEffectInstance(BuiltInRegistries.MOB_EFFECT.wrapAsHolder(ModEffects.UNSEEN_MALICE.get()), -1, 0,
                false, true, true));
        player.addEffect(new MobEffectInstance(MobEffects.INVISIBILITY, -1, 0,
                false, false, true));
    }

    public static void grantCallToWar(ServerPlayer player) {
        if (!player.hasEffect(BuiltInRegistries.MOB_EFFECT.wrapAsHolder(ModEffects.WARPATH.get()))) {
            player.addEffect(new MobEffectInstance(BuiltInRegistries.MOB_EFFECT.wrapAsHolder(ModEffects.CALL_TO_WAR.get()), -1, 0,
                    false, true, true));
        }
    }

    private static void onHostileAction(ServerPlayer player) {
        if (player.hasEffect(BuiltInRegistries.MOB_EFFECT.wrapAsHolder(ModEffects.UNSEEN_MALICE.get()))) {
            player.removeEffect(BuiltInRegistries.MOB_EFFECT.wrapAsHolder(ModEffects.UNSEEN_MALICE.get()));
            player.removeEffect(MobEffects.INVISIBILITY);
            player.level().playSound(null, player.blockPosition(), SoundEvents.GLASS_BREAK,
                    SoundSource.PLAYERS, 0.55f, 0.65f);
        }
        if (!player.hasEffect(BuiltInRegistries.MOB_EFFECT.wrapAsHolder(ModEffects.CALL_TO_WAR.get()))) {
            return;
        }
        player.removeEffect(BuiltInRegistries.MOB_EFFECT.wrapAsHolder(ModEffects.CALL_TO_WAR.get()));
        player.addEffect(new MobEffectInstance(BuiltInRegistries.MOB_EFFECT.wrapAsHolder(ModEffects.WARPATH.get()), WARPATH_TICKS));
        // Resistance I is exactly 20% multiplicative damage reduction. Speed and damage are
        // attribute modifiers on the Warpath effect itself, also multiplicative.
        player.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, WARPATH_TICKS, 0));
        player.level().playSound(null, player.blockPosition(), SoundEvents.RAID_HORN.value(),
                SoundSource.PLAYERS, 1.0f, 1.15f);
    }

    private static void extendWarpath(ServerPlayer player) {
        var active = player.getEffect(BuiltInRegistries.MOB_EFFECT.wrapAsHolder(ModEffects.WARPATH.get()));
        if (active == null) {
            return;
        }
        var duration = Math.min(WARPATH_MAX_TICKS, active.getDuration() + WARPATH_KILL_BONUS);
        player.addEffect(new MobEffectInstance(BuiltInRegistries.MOB_EFFECT.wrapAsHolder(ModEffects.WARPATH.get()), duration));
        player.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, duration, 0));
    }
}
