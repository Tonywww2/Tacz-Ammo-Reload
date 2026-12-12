package com.tacz_caliber_ammo.platform.item;

import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/** Keeps the Minecraft use-result signature at the loader boundary. */
public abstract class PlatformItem extends Item {
    protected PlatformItem(Properties properties) {
        super(properties);
    }

    @Override
    public final InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        onUse(level, player, hand, stack);
        return InteractionResultHolder.success(stack);
    }

    protected abstract void onUse(Level level, Player player, InteractionHand hand, ItemStack stack);
}
