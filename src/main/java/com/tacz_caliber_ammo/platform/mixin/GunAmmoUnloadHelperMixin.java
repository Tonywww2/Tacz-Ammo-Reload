package com.tacz_caliber_ammo.platform.mixin;

import com.tacz.guns.api.item.gun.AbstractGunItem;
import com.tacz.guns.resource.index.CommonGunIndex;
import com.tacz.guns.util.GunAmmoUnloadHelper;
import com.tacz_caliber_ammo.core.reload.UnloadHandler;
import com.tacz_caliber_ammo.platform.reload.PlatformAmmoReturns;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import org.spongepowered.asm.mixin.injection.callback.LocalCapture;
//? if forge {
import net.minecraftforge.items.IItemHandler;
//?} else {
/*import net.neoforged.neoforge.items.IItemHandler;
*///?}

@Mixin(value = GunAmmoUnloadHelper.class, remap = false)
public abstract class GunAmmoUnloadHelperMixin {
    @Shadow
    private static int returnToAmmoBoxes(IItemHandler inventory, ResourceLocation id, int size, int count) {
        throw new AssertionError();
    }

    // TaCZ has already checked the request and resolved counts, chamber and return policy here.
    @Inject(method = "unloadAmmo", cancellable = true, locals = LocalCapture.CAPTURE_FAILHARD,
            at = @At(value = "INVOKE", target = "Lcom/tacz/guns/api/TimelessAPI;getCommonAmmoIndex(Lnet/minecraft/resources/ResourceLocation;)Ljava/util/Optional;"))
    private static void tca$settle(LivingEntity shooter, ItemStack stack, AbstractGunItem gun,
            CommonGunIndex index, boolean unloadBarrel, int amount, CallbackInfoReturnable<Integer> cir,
            int current, int magazine, boolean chambered, int unloaded, boolean returnAmmo, boolean dummy,
            ResourceLocation nativeId) {
        int result = UnloadHandler.settle(stack, gun, current, magazine, chambered, returnAmmo && !dummy,
                nativeId, PlatformAmmoReturns.to(shooter, GunAmmoUnloadHelperMixin::returnToAmmoBoxes));
        if (result >= 0) cir.setReturnValue(result);
    }
}
