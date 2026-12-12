package com.tacz_caliber_ammo.platform.events;

import com.tacz.guns.init.ModCreativeTabs;
import com.tacz_caliber_ammo.content.pouch.Pouch;
import com.tacz_caliber_ammo.core.ModInfo;

//? if forge {
import net.minecraftforge.event.BuildCreativeModeTabContentsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
//?} else {
/*import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
*///?}

//? if forge {
@Mod.EventBusSubscriber(modid = ModInfo.MODID, bus = Mod.EventBusSubscriber.Bus.MOD)
//?} else {
/*@EventBusSubscriber(modid = ModInfo.MODID, bus = EventBusSubscriber.Bus.MOD)
*///?}
public final class CreativeTabEvents {

    @SubscribeEvent
    public static void onBuildTabContents(BuildCreativeModeTabContentsEvent event) {
        if (event.getTabKey() == ModCreativeTabs.OTHER_TAB.getKey()) {
            event.accept(Pouch.ITEM.get());
        }
    }

    private CreativeTabEvents() {
    }
}
