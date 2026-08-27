package com.cleannrooster.divineencounters.fabric;

import com.cleannrooster.divineencounters.client.DivineEncountersClient;
import net.fabricmc.api.ClientModInitializer;

/// Fabric client entrypoint.
///
/// There is no world-render shim here any more. This mod used to draw its own slashes after
/// translucent terrain, from its own packet; Boss Blueprint API now draws every attack from the same
/// geometry it claims with and registers its own client runtime, so the only thing left for a loader
/// to do is call common init.
public final class DivineEncountersFabricClient implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        DivineEncountersClient.init();
    }
}
