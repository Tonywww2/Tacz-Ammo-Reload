package com.tacz_caliber_ammo.platform.reload;

import com.tacz.guns.api.item.builder.AmmoItemBuilder;
import com.tacz_caliber_ammo.core.reload.UnloadHandler;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
//? if forge {
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.ItemHandlerHelper;
//?} else {
/*import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.ItemHandlerHelper;
*///?}

/** Use TaCZ's own box capacity and eligibility rules for each distinct item ID. */
public final class PlatformAmmoReturns {
    private PlatformAmmoReturns() {}

    @FunctionalInterface
    public interface Boxes {
        int insert(IItemHandler handler, ResourceLocation id, int size, int count);
    }

    public static UnloadHandler.ReturnItems to(LivingEntity entity, Boxes boxes) {
        return (id, size, count) -> {
            //? if forge {
            var inventory = entity.getCapability(ForgeCapabilities.ITEM_HANDLER, null).orElse(null);
            //?} else {
            /*var inventory = entity.getCapability(Capabilities.ItemHandler.ENTITY);
            *///?}
            int left = inventory == null ? count : boxes.insert(inventory, id, size, count);
            while (left > 0) {
                int portion = Math.min(left, size);
                var item = AmmoItemBuilder.create().setId(id).setCount(portion).build();
                if (entity instanceof Player player) {
                    ItemHandlerHelper.giveItemToPlayer(player, item);
                } else {
                    var overflow = inventory == null ? item : ItemHandlerHelper.insertItemStacked(inventory, item, false);
                    if (!overflow.isEmpty()) entity.spawnAtLocation(overflow);
                }
                left -= portion;
            }
        };
    }
}
