package com.tacz_caliber_ammo.core.caliber;

import java.nio.file.Path;
import java.util.zip.ZipFile;

import com.tacz.guns.api.TimelessAPI;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

class NativeAmmoMappingTest {
    @Test
    void everyBundledAmmoIdHasACaliber() throws Exception {
        String directory = "assets/tacz/custom/tacz_default_gun/data/tacz/index/ammo/";
        var artifact = TimelessAPI.class.getProtectionDomain().getCodeSource().getLocation();
        try (var jar = new ZipFile(Path.of(artifact.toURI()).toFile())) {
            var ids = jar.stream().map(e -> e.getName())
                    .filter(path -> path.startsWith(directory) && path.endsWith(".json"))
                    .map(path -> path.substring(directory.length(), path.length() - ".json".length()))
                    .toList();
            assertFalse(ids.isEmpty(), "Check the default pack path in " + artifact);
            for (var id : ids) {
                var nativeId = ResourceLocation.tryParse("tacz:" + id);
                assertNotEquals(CaliberManager.NONE, CaliberManager.getAmmoCaliber(nativeId), id);
            }
        }
    }
}
