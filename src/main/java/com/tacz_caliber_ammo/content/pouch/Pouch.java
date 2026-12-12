package com.tacz_caliber_ammo.content.pouch;

import java.util.function.Supplier;

import com.tacz_caliber_ammo.platform.pouch.PouchRegistries;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.Item;

/** The item and its menu must be declared before registry events fire. */
public final class Pouch {
    public static final Supplier<Item> ITEM =
            PouchRegistries.registerItem(() -> new AmmoPouchItem(new Item.Properties().stacksTo(1)));
    public static final Supplier<MenuType<AmmoPouchMenu>> MENU = PouchRegistries.registerMenu();

    private Pouch() {}

    public static void bootstrap() {
        // Loading this class declares both deferred entries.
    }
}
