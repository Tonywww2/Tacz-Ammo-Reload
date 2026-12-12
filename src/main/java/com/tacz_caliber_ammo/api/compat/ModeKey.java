package com.tacz_caliber_ammo.api.compat;

import com.tacz_caliber_ammo.core.ModInfo;

import net.minecraft.resources.ResourceLocation;

public record ModeKey(ResourceLocation provider, String mode, ResourceLocation variant) {

    public static final ModeKey MAIN = new ModeKey(ModInfo.prefix("base"), "main", null);

    public String storageKey() {
        return this.provider + "|" + this.mode + "|" + (this.variant == null ? "" : this.variant.toString());
    }
}
