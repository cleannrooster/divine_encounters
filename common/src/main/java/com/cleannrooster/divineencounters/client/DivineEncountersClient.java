package com.cleannrooster.divineencounters.client;

import com.cleannrooster.divineencounters.client.combat.BoltRenderer;
import com.cleannrooster.divineencounters.content.malice.client.MaliceEchoRenderer;
import com.cleannrooster.divineencounters.content.malice.client.VisageOfMaliceRenderer;
import com.cleannrooster.divineencounters.client.particle.DivineSparkParticle;
import com.cleannrooster.divineencounters.content.visage.client.VisageOfWarRenderer;
import com.cleannrooster.divineencounters.particle.TintedParticleOptions;
import com.cleannrooster.divineencounters.registry.ModEntities;
import com.cleannrooster.divineencounters.registry.ModParticles;
import dev.architectury.registry.client.level.entity.EntityRendererRegistry;
import dev.architectury.registry.client.particle.ParticleProviderRegistry;

/// Common client setup, invoked from each loader's client entrypoint.
///
/// There is no attack renderer here any more. Boss Blueprint API draws every wind-up cage and every
/// slash from the same geometry it claims with, and its client runtime registers itself — which is
/// the point of handing the attacks over, and the reason this mod no longer ships a second renderer
/// that could disagree with its own hit test.
public final class DivineEncountersClient {
    private DivineEncountersClient() {
    }

    public static void init() {
        EntityRendererRegistry.register(ModEntities.VISAGE_OF_WAR, VisageOfWarRenderer::new);
        EntityRendererRegistry.register(ModEntities.VISAGE_OF_MALICE, VisageOfMaliceRenderer::new);
        EntityRendererRegistry.register(ModEntities.MALICE_ECHO, MaliceEchoRenderer::new);
        EntityRendererRegistry.register(ModEntities.BOLT, BoltRenderer::new);

        ParticleProviderRegistry.register(ModParticles.DIVINE_SPARK,
                (ParticleProviderRegistry.DeferredParticleProvider<TintedParticleOptions>)
                        DivineSparkParticle.SparkProvider::new);
        ParticleProviderRegistry.register(ModParticles.DIVINE_MOTE,
                (ParticleProviderRegistry.DeferredParticleProvider<TintedParticleOptions>)
                        DivineSparkParticle.MoteProvider::new);
        ParticleProviderRegistry.register(ModParticles.MALICE_MOTE,
                (ParticleProviderRegistry.DeferredParticleProvider<TintedParticleOptions>)
                        DivineSparkParticle.MoteProvider::new);
    }
}
