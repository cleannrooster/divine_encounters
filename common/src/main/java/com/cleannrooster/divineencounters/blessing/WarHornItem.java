package com.cleannrooster.divineencounters.blessing;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;

public final class WarHornItem extends Item {
    private static final double RANGE = 16.0;
    private static final int COOLDOWN = 60 * 20;

    public WarHornItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, net.minecraft.world.entity.player.Player player,
                                                   InteractionHand hand) {
        var stack = player.getItemInHand(hand);
        if (!level.isClientSide && player instanceof ServerPlayer serverPlayer) {
            level.playSound(null, player.blockPosition(), SoundEvents.RAID_HORN.value(),
                    SoundSource.PLAYERS, 2.0f, 1.0f);
            var area = new AABB(player.blockPosition()).inflate(RANGE);
            for (var nearby : level.getEntitiesOfClass(ServerPlayer.class, area)) {
                DivineBlessings.grantCallToWar(nearby);
            }
            player.getCooldowns().addCooldown(this, COOLDOWN);
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
    }
}
