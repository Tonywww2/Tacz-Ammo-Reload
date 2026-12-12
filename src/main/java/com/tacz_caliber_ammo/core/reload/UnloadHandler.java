package com.tacz_caliber_ammo.core.reload;

import java.util.LinkedHashMap;
import java.util.Map;

import com.tacz.guns.api.TimelessAPI;
import com.tacz.guns.api.item.gun.AbstractGunItem;
import com.tacz.guns.resource.index.CommonAmmoIndex;
import com.tacz_caliber_ammo.core.compat.CompatibilityRuntime;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

/** The official action decides what may be removed. TCA supplies the IDs for those exact rounds. */
public final class UnloadHandler {
    private UnloadHandler() {}

    @FunctionalInterface
    public interface ReturnItems {
        void give(ResourceLocation id, int stackSize, int count);
    }

    /** Only TaCZ's extended-magazine path calls dropAllAmmo. It never requests the chamber. */
    public static boolean unloadMagazine(ServerPlayer player, ItemStack stack) {
        if (!(stack.getItem() instanceof AbstractGunItem gun) || gun.useInventoryAmmo(stack)
                || gun.getCurrentAmmoCount(stack) <= 0 || LoadedAmmoSequence.getSequence(stack).isEmpty()) {
            return false;
        }
        if (player.isCreative() || gun.useDummyAmmo(stack)) {
            return false; // TaCZ owns creative refill and dummy/fuel accounting.
        }
        gun.unloadAmmo(stack, player, false, -1);
        return true;
    }

    /** Return -1 to continue native settlement, 0 to reject, or the actual number unloaded. */
    public static int settle(ItemStack stack, AbstractGunItem gun, int current, int magazine,
            boolean chambered, boolean returnItems, ResourceLocation nativeId, ReturnItems sink) {
        var sequence = LoadedAmmoSequence.getSequence(stack);
        var barrel = LoadedAmmoSequence.peekBarrelAmmo(stack);
        if (sequence.isEmpty() && barrel == null) return -1;

        var logical = CompatibilityRuntime.resolveGunMode(stack).logicalAmmoId();
        var plan = UnloadPlan.split(sequence, current, magazine, chambered, barrel,
                logical != null ? logical : nativeId);
        if (!returnItems) {
            // Native dummy, infinite, fuel and creative branches do not require valid item indices.
            updateTracking(stack, plan);
            return -1;
        }

        // Preflight every type, including the chamber, before changing the gun or inventory.
        Map<ResourceLocation, Integer> amounts = new LinkedHashMap<>();
        Map<ResourceLocation, Integer> sizes = new LinkedHashMap<>();
        for (Round round : plan.returned()) {
            if (round.ammoId() == null) return 0;
            amounts.merge(round.ammoId(), round.count(), Integer::sum);
        }
        for (var id : amounts.keySet()) {
            int size = TimelessAPI.getCommonAmmoIndex(id).map(CommonAmmoIndex::getStackSize).orElse(0);
            if (size <= 0) return 0;
            sizes.put(id, size);
        }
        // The native item definition has passed validation. TaCZ can handle the entire return unchanged.
        if (amounts.size() == 1 && amounts.containsKey(nativeId)) {
            updateTracking(stack, plan);
            return -1;
        }
        if (magazine > 0) gun.setCurrentAmmoCount(stack, current - magazine);
        if (chambered) gun.setBulletInBarrel(stack, false);
        updateTracking(stack, plan);
        amounts.forEach((id, count) -> sink.give(id, sizes.get(id), count));
        return magazine + (chambered ? 1 : 0);
    }

    private static void updateTracking(ItemStack stack, UnloadPlan plan) {
        LoadedAmmoSequence.setSequence(stack, plan.remaining());
        if (plan.clearBarrel()) LoadedAmmoSequence.setBarrelAmmo(stack, null);
    }
}
