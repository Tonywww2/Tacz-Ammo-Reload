package com.tacz_caliber_ammo.platform.datagen;

import com.tacz_caliber_ammo.content.Content;
import com.tacz_caliber_ammo.core.ModInfo;

//? if forge {
import net.minecraftforge.data.event.GatherDataEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
//?} else {
/*import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.data.event.GatherDataEvent;
*///?}

//? if forge {
@Mod.EventBusSubscriber(modid = ModInfo.MODID, bus = Mod.EventBusSubscriber.Bus.MOD)
//?} else {
/*@EventBusSubscriber(modid = ModInfo.MODID, bus = EventBusSubscriber.Bus.MOD)
*///?}
public final class DataGenerationEvents {

    @SubscribeEvent
    public static void onGatherData(GatherDataEvent event) {
        Content.gather(event.getGenerator(), event.getGenerator().getPackOutput(), event.includeServer());
    }

    private DataGenerationEvents() {
    }
}
