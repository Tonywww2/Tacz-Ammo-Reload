package com.tacz_caliber_ammo.api.compat;

import java.util.OptionalInt;

@FunctionalInterface
public interface ShotOverrideProvider {

    OptionalInt resolveBulletAmount(ShotContext context);
}
