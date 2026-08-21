package com.cleannrooster.divineencounters.fabric.mixin;

import com.cleannrooster.divineencounters.blessing.DivineBlessings;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.layers.HumanoidArmorLayer;
import net.minecraft.client.renderer.entity.layers.ItemInHandLayer;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Suppresses equipment even when another renderer or mod invokes player layers independently. */
@Mixin({HumanoidArmorLayer.class, ItemInHandLayer.class})
public abstract class UnseenEquipmentLayerMixin {
    @Inject(method = "render(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;ILnet/minecraft/world/entity/LivingEntity;FFFFFF)V",
            at = @At("HEAD"), cancellable = true)
    private void divineEncounters$hideUnseenEquipment(PoseStack poseStack, MultiBufferSource buffers,
                                                       int packedLight, LivingEntity entity,
                                                       float limbSwing, float limbSwingAmount,
                                                       float partialTick, float ageInTicks,
                                                       float netHeadYaw, float headPitch,
                                                       CallbackInfo callback) {
        if (DivineBlessings.hasUnseenMalice(entity)) {
            callback.cancel();
        }
    }
}
