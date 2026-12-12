package com.tacz_caliber_ammo.platform.pouch;

import java.util.function.Supplier;

import com.tacz_caliber_ammo.content.pouch.AmmoPouchMenu;
import com.tacz_caliber_ammo.core.ModInfo;

import net.minecraft.core.registries.Registries;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.Item;
//? if forge {
import net.minecraftforge.common.extensions.IForgeMenuType;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
//?} else {
/*import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.extensions.IMenuTypeExtension;
import net.neoforged.neoforge.registries.DeferredRegister;
*///?}

public final class PouchRegistries {

    private static final DeferredRegister<Item> ITEMS =
            DeferredRegister.create(Registries.ITEM, ModInfo.MODID);
    private static final DeferredRegister<MenuType<?>> MENUS =
            DeferredRegister.create(Registries.MENU, ModInfo.MODID);

    public static Supplier<Item> registerItem(Supplier<Item> factory) {
        return ITEMS.register("ammo_pouch", factory);
    }
    public static Supplier<MenuType<AmmoPouchMenu>> registerMenu() {
        //? if forge {
        return MENUS.register("ammo_pouch", () -> IForgeMenuType.create(AmmoPouchMenu::new));
        //?} else {
        /*return MENUS.register("ammo_pouch", () -> IMenuTypeExtension.create(AmmoPouchMenu::new));
        *///?}
    }

    public static void register(IEventBus modBus) {
        ITEMS.register(modBus);
        MENUS.register(modBus);
    }

    private PouchRegistries() {
    }
}
