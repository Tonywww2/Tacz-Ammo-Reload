package com.tacz_caliber_ammo;

import com.tacz_caliber_ammo.compat.Compat;
import com.tacz_caliber_ammo.content.Content;
import com.tacz_caliber_ammo.core.Core;
import com.tacz_caliber_ammo.core.ModInfo;

/** Loader-neutral registration order. */
public final class TaczCaliberAmmo {
    private TaczCaliberAmmo() {}

    public static void init() {
        Core.bootstrap();
        Content.bootstrap();
        Compat.bootstrap();
        ModInfo.LOGGER.info("[{}] TacZ Caliber Ammo loaded.", ModInfo.MODID);
    }
}
