package com.tacz_caliber_ammo.platform.mixin.client;

import java.util.List;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.tacz.guns.api.item.IGun;
import com.tacz.guns.resource.pojo.data.gun.GunData;
import com.tacz.guns.client.gui.overlay.GunHudOverlay;
import com.tacz_caliber_ammo.api.compat.GunModeContext;
import com.tacz_caliber_ammo.content.pouch.PouchReloadSource;
import com.tacz_caliber_ammo.core.client.TooltipHandler;
import com.tacz_caliber_ammo.core.compat.CompatibilityRuntime;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.item.ItemStack;
//? if forge {
import net.minecraftforge.client.gui.overlay.ForgeGui;
//?}

/** Count pouch contents once per upstream HUD cache refresh. */
@Mixin(value = GunHudOverlay.class, priority = 900, remap = false)
public class GunHudOverlayMixin {

    private static final ResourceLocation ARCANA_ID = ResourceLocation.tryParse("taczexpands:arcana");

    @Shadow
    private static int cacheInventoryAmmoCount;

    @Inject(method = "handleCacheCount", at = @At(value = "FIELD",
            target = "Lcom/tacz/guns/client/gui/overlay/GunHudOverlay;cacheInventoryAmmoCount:I",
            opcode = org.objectweb.asm.Opcodes.PUTSTATIC, shift = At.Shift.AFTER))
    private static void tacz_caliber_ammo$addPouchAmmo(LocalPlayer player, ItemStack stack, GunData data,
            IGun gun, CallbackInfo ci) {
        if (!gun.useDummyAmmo(stack) && cacheInventoryAmmoCount >= 0 && cacheInventoryAmmoCount < 9999) {
            cacheInventoryAmmoCount += PouchReloadSource.countUsableAmmo(player.getInventory(), stack);
        }
    }

    //? if forge {
    @Inject(method = "render", at = @At("TAIL"), require = 0)
    private void tacz_caliber_ammo$replaceArcanaAmmoIcon(ForgeGui gui, GuiGraphics graphics,
            float partialTick, int screenWidth, int screenHeight, CallbackInfo ci) {
        List<String> caliberNames = tacz_caliber_ammo$arcanaCaliberNames();
        if (caliberNames.isEmpty()) {
            return;
        }

        Minecraft minecraft = Minecraft.getInstance();
        int iconX = screenWidth - 139;
        int iconY = screenHeight - 42;
        int rowRight = iconX + 16;
        int tagY = Math.max(2, iconY - (caliberNames.size() - 1) * 18);
        graphics.pose().pushPose();
        graphics.pose().translate(0, 0, 200);
        for (String caliberName : caliberNames) {
            int textWidth = minecraft.font.width(caliberName);
            int left = Math.max(2, rowRight - textWidth - 4);
            graphics.fill(left, tagY, rowRight, tagY + 16, 0xFF101010);
            graphics.drawString(minecraft.font, caliberName, left + 2, tagY + 4, 0xFFFFFF, true);
            tagY += 18;
        }
        graphics.pose().popPose();
    }

    private static List<String> tacz_caliber_ammo$arcanaCaliberNames() {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player == null) {
            return List.of();
        }
        ItemStack gun = minecraft.player.getMainHandItem();
        if (!(gun.getItem() instanceof IGun)) {
            return List.of();
        }
        GunModeContext mode = CompatibilityRuntime.resolveGunMode(gun);
        if (!ARCANA_ID.equals(mode.source())) {
            return List.of();
        }
        return TooltipHandler.gunCaliberNames(mode.activeGunId());
    }
    //?}
}
