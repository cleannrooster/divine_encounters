package com.cleannrooster.divineencounters.neoforge;

import com.cleannrooster.divineencounters.blessing.DivineBlessings;
import net.neoforged.neoforge.client.event.RenderPlayerEvent;
import net.neoforged.neoforge.common.NeoForge;

public final class UnseenPlayerRenderHook {
    private UnseenPlayerRenderHook() {}

    public static void register() {
        NeoForge.EVENT_BUS.addListener((RenderPlayerEvent.Pre event) -> {
            if (DivineBlessings.hasUnseenMalice(event.getEntity())) {
                event.setCanceled(true);
            }
        });
    }
}
