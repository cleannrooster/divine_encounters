package com.cleannrooster.divineencounters;

import com.cleannrooster.divineencounters.combat.DivineAttacks;
import com.cleannrooster.divineencounters.config.DivineConfig;
import com.cleannrooster.divineencounters.combat.net.AttackNetwork;
import com.cleannrooster.divineencounters.encounter.EncounterManager;
import com.cleannrooster.divineencounters.omen.DivineOmens;
import com.cleannrooster.divineencounters.omen.OmenCommand;
import com.cleannrooster.divineencounters.omen.OmenDrops;
import com.cleannrooster.divineencounters.omen.OmenWatcher;
import com.cleannrooster.divineencounters.shrine.ShrineInteraction;
import dev.architectury.event.events.common.LifecycleEvent;
import com.cleannrooster.divineencounters.registry.ModBlocks;
import com.cleannrooster.divineencounters.registry.ModCreativeTabs;
import com.cleannrooster.divineencounters.registry.ModEntities;
import com.cleannrooster.divineencounters.registry.ModItems;
import com.cleannrooster.divineencounters.registry.ModParticles;
import com.cleannrooster.divineencounters.registry.ModSounds;
import com.cleannrooster.divineencounters.registry.ModBlocks;
import com.cleannrooster.divineencounters.registry.ModEffects;
import com.cleannrooster.divineencounters.blessing.DivineBlessings;
import net.minecraft.resources.ResourceLocation;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/// Common entrypoint for Divine Encounters. Each loader calls {@link #init()} from its own entrypoint;
/// loader-specific wiring (entity attributes, client renderers, render hooks) stays in the fabric/neoforge
/// source sets.
///
/// Layout: the shared combat framework lives under {@code combat} (see
/// {@link com.cleannrooster.divineencounters.combat.DirectionalAttack}); each boss's own code lives under
/// {@code content.<boss>}. Adding a boss means a new {@code content.<name>} package plus entries in the
/// mod-wide registry classes — the attack system itself should not need to change.
public final class DivineEncounters {
    public static final String MOD_ID = "divine_encounters";
    public static final Logger LOGGER = LoggerFactory.getLogger("Divine Encounters");

    private DivineEncounters() {
    }

    public static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(MOD_ID, path);
    }

    public static void init() {
        // First, before anything reads a number from it. Attack definitions and attribute suppliers
        // are both built during registration below, and they bake their values in as they go.
        DivineConfig.load();

        ModEntities.ENTITY_TYPES.register();
        // Blocks before items: the vessels' BlockItems ask ModBlocks for their block.
        ModBlocks.BLOCKS.register();
        ModItems.ITEMS.register();
        ModEffects.EFFECTS.register();
        ModParticles.PARTICLE_TYPES.register();
        ModSounds.SOUND_EVENTS.register();
        ModCreativeTabs.TABS.register();
        ModCreativeTabs.appendItems();

        // Attack definitions must be registered identically on both sides: the server resolves damage from
        // them, the client rebuilds the visual from the same entry using only the id carried by the packet.
        DivineAttacks.bootstrap();
        AttackNetwork.register();
        // Arenas and the omens that summon them. Must register before items, which reference them.
        DivineOmens.bootstrap();
        // Server-tick driver for live arenas, plus clean teardown on shutdown.
        EncounterManager.register();
        // Watches armed players for somewhere their omen will take hold.
        OmenWatcher.register();
        // Omens that arrive by killing rather than by praying.
        OmenDrops.register();
        OmenCommand.register();
        // Lodestone + lectern shrines: an empty-handed click on the base submits the prayer above.
        ShrineInteraction.register();
        // The other route to both bosses — a pedestal arena in flat country and dead trees in the
        // forest, each holding a vessel that releases its boss when broken — needs no code at all.
        // Both are jigsaw structures declared in data; see the worldgen.DivineWorldgen javadoc.
        // Independent of the omen pipeline: nothing there manifests or retracts anything.
        DivineBlessings.register();

        // Write the config back once everything has had a chance to declare itself.
        //
        // Deferred to server start rather than done here, and that is not a stylistic choice. The
        // file should list the boss attributes, which means something has to have called
        // `createAttributes()` first — and the obvious fix, calling it from this method, throws on
        // NeoForge: common init runs in the mod constructor, well before the attribute registry is
        // bound, so touching `LivingEntity.createLivingAttributes()` there dies on NeoForge's own
        // `neoforge:swim_speed`. The two loaders build attributes at their own correct moments
        // (Fabric right after this returns, NeoForge from a mod-bus event) and both are comfortably
        // before a server exists, so this is the first point at which the full picture is available
        // and it is safe to ask for it.
        LifecycleEvent.SERVER_BEFORE_START.register(server -> DivineConfig.save());

        LOGGER.info("Divine Encounters common init complete.");
    }
}
