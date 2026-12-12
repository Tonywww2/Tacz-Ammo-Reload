package com.tacz_caliber_ammo.platform;

import com.tacz_caliber_ammo.TaczCaliberAmmo;
import com.tacz_caliber_ammo.core.ModInfo;
import com.tacz_caliber_ammo.platform.pouch.PouchRegistries;

//? if forge {
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
//?} else {
/*import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
*///?}

@Mod(ModInfo.MODID)
public final class ModEntrypoint {

    //? if forge {
    @SuppressWarnings("removal")
    public ModEntrypoint() {
        IEventBus modBus = FMLJavaModLoadingContext.get().getModEventBus();
        PlatformConfig.register();
        TaczCaliberAmmo.init();
        PouchRegistries.register(modBus);
    }
    //?} else {
    /*public ModEntrypoint(IEventBus modBus, ModContainer container) {
        PlatformConfig.register(container);
        TaczCaliberAmmo.init();
        PouchRegistries.register(modBus);
    }
    *///?}
}
