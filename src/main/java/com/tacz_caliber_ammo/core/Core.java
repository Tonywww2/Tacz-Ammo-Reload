package com.tacz_caliber_ammo.core;

import com.tacz_caliber_ammo.core.compat.CompatibilityRuntime;

public final class Core {
    private Core() {}

    public static void bootstrap() {
        CompatibilityRuntime.initialize();
    }
}
