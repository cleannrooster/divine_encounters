package com.cleannrooster.divineencounters.fabric.mixin;

import com.cleannrooster.divineencounters.blessing.DivineBlessings;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ItemInHandRenderer.class)
public abstract class UnseenFirstPersonMixin {
    @Inject(method = "renderHandsWithItems", at = @At("HEAD"), cancellable = true)
    private void divineEncounters$hideInvisibleHands(float partialTick, PoseStack poseStack,
                                                      MultiBufferSource.BufferSource buffers,
                                                      LocalPlayer player, int packedLight,
                                                      CallbackInfo callback) {
        if (DivineBlessings.hasUnseenMalice(player)) {
            callback.cancel();
        }
    }
}
