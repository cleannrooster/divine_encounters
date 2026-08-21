package com.cleannrooster.divineencounters.fabric.mixin;

import com.cleannrooster.divineencounters.blessing.DivineBlessings;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Cancelling the whole player renderer also suppresses armor, held items and every render layer. */
@Mixin(PlayerRenderer.class)
public abstract class UnseenPlayerRenderMixin {
    @Inject(method = "render(Lnet/minecraft/client/player/AbstractClientPlayer;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V",
            at = @At("HEAD"), cancellable = true)
    private void divineEncounters$hideUnseen(AbstractClientPlayer player, float yaw, float partialTick,
                                              PoseStack poseStack, MultiBufferSource buffers,
                                              int packedLight, CallbackInfo callback) {
        if (DivineBlessings.hasUnseenMalice(player)) {
            callback.cancel();
        }
    }
}
