package com.tacz_caliber_ammo.content;

import com.tacz_caliber_ammo.content.ammo.data.CaliberAmmoDataProvider;
import com.tacz_caliber_ammo.content.ammo.data.GunCaliberModifyProvider;
import com.tacz_caliber_ammo.content.pouch.Pouch;

import net.minecraft.data.DataGenerator;
import net.minecraft.data.PackOutput;

/** Runtime registration and datagen catalogue. */
public final class Content {

    private Content() {
    }

    public static void bootstrap() {
        Pouch.bootstrap();
    }

    public static void gather(DataGenerator generator, PackOutput output, boolean includeServer) {
        generator.addProvider(includeServer, new CaliberAmmoDataProvider(output));
        generator.addProvider(includeServer, new GunCaliberModifyProvider(output));
    }
}
