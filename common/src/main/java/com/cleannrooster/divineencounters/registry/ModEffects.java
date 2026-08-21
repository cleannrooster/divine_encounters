package com.cleannrooster.divineencounters.registry;

import com.cleannrooster.divineencounters.DivineEncounters;
import com.cleannrooster.divineencounters.blessing.BlessingEffect;
import dev.architectury.registry.registries.DeferredRegister;
import dev.architectury.registry.registries.RegistrySupplier;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;

public final class ModEffects {
    public static final DeferredRegister<MobEffect> EFFECTS =
            DeferredRegister.create(DivineEncounters.MOD_ID, Registries.MOB_EFFECT);

    public static final RegistrySupplier<MobEffect> UNSEEN_MALICE =
            EFFECTS.register("unseen_malice", () -> new BlessingEffect(0x31203d));
    public static final RegistrySupplier<MobEffect> CALL_TO_WAR =
            EFFECTS.register("call_to_war", () -> new BlessingEffect(0xb87932));
    public static final RegistrySupplier<MobEffect> WARPATH =
            EFFECTS.register("warpath", () -> new BlessingEffect(0xa32620)
                    .addAttributeModifier(Attributes.MOVEMENT_SPEED,
                            DivineEncounters.id("warpath_speed"), 0.20,
                            AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL)
                    .addAttributeModifier(Attributes.ATTACK_DAMAGE,
                            DivineEncounters.id("warpath_damage"), 0.20,
                            AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));

    private ModEffects() {}
}
