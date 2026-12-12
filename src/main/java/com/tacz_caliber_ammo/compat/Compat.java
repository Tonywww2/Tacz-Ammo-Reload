package com.tacz_caliber_ammo.compat;

import java.util.List;
import java.util.Set;

import com.tacz_caliber_ammo.core.compat.CompatibilityDescriptor;
import com.tacz_caliber_ammo.core.compat.CompatibilityRuntime;
import com.tacz_caliber_ammo.core.compat.ModRequirement;

import net.minecraft.resources.ResourceLocation;

/** Do not resolve optional mod classes until all required mods are present. */
public final class Compat {
    private Compat() {}

    public static void bootstrap() {
        var arcana = new ModRequirement("taczexpands", Set.of("1.1.4"), true);
        CompatibilityRuntime.loadDescriptor(new CompatibilityDescriptor(
                ResourceLocation.tryParse("taczexpands:arcana"), List.of(arcana),
                "com.tacz_caliber_ammo.compat.arcana.ArcanaCompatibilityModule"));
    }
}
