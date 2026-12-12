package com.tacz_caliber_ammo.content.ammo.data;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.tacz_caliber_ammo.core.ModInfo;
import com.tacz_caliber_ammo.platform.datagen.GenerationDialect;

/** Recipes and tab icons generated for the ammunition workbench. */
final class AmmoWorkbenchData {
    private static final String NS = ModInfo.MODID;

    private AmmoWorkbenchData() {}

    // ==== 弹药配方（tacz:gun_smith_table_crafting）====

    static JsonObject buildAdvancedWorkbenchRecipe() {
        JsonArray pattern = new JsonArray();
        pattern.add("IRI");
        pattern.add("CWC");
        pattern.add("IRI");

        JsonObject key = new JsonObject();
        key.add("C", tagIngredient(GenerationDialect.copperIngotTag()));
        key.add("I", tagIngredient(GenerationDialect.ironIngotTag()));
        key.add("R", itemIngredient("minecraft:redstone"));
        key.add("W", itemIngredient("tacz:workbench_a"));

        JsonObject recipe = new JsonObject();
        recipe.addProperty("type", "minecraft:crafting_shaped");
        recipe.add("pattern", pattern);
        recipe.add("key", key);
        recipe.add("result", GenerationDialect.workbenchResult(NS + ":advanced_ammo_workbench"));
        return recipe;
    }

    /**
     * 参考 TacZ 原版弹药配方（铜锭 + 火药）按类别定基线；<b>穿甲越高铜越多</b>，穿甲 ≥ 40 额外加铁粒（AP 代价）。
     * 输出 {@code result.id = tacz_caliber_ammo:<口径>/<型号>}，即制枪台产出对应 NBT 弹药。
     */
    static JsonObject buildRecipe(String calId, String model, String category, int pen) {
        int baseCu;
        int baseGp;
        int count;
        switch (category == null ? "" : category.trim()) {
            case "手枪":
                baseCu = 10; baseGp = 2; count = 45; break;
            case "PDW":
                baseCu = 12; baseGp = 2; count = 48; break;
            case "步枪":
                baseCu = 15; baseGp = 3; count = 40; break;
            case "霰弹枪":
                baseCu = 15; baseGp = 5; count = 18; break;
            case "榴弹":
                baseCu = 12; baseGp = 8; count = 6; break;
            default: // 信号弹等
                baseCu = 10; baseGp = 2; count = 24; break;
        }
        int copper = baseCu + (int) Math.round(pen / 6.0);                    // 高穿 -> 更多铜
        int ironNugget = pen >= 40 ? (int) Math.round((pen - 30) / 6.0) : 0;  // AP -> 加铁芯
        JsonArray materials = new JsonArray();
        materials.add(material(GenerationDialect.copperIngotTag(), Math.max(1, copper)));
        materials.add(material(GenerationDialect.gunpowderTag(), Math.max(1, baseGp)));
        if (ironNugget > 0) {
            materials.add(material(GenerationDialect.ironNuggetTag(), ironNugget));
        }
        JsonObject result = new JsonObject();
        result.addProperty("type", "ammo");
        // 每口径单开一页：group = 本命名空间口径 id，对应 advanced_ammo_workbench 里为该口径生成的 tab
        result.addProperty("group", NS + ":" + calId);
        result.addProperty("id", NS + ":" + calId + "/" + model);
        result.addProperty("count", count);
        JsonObject recipe = new JsonObject();
        recipe.add("materials", materials);
        recipe.add("result", result);
        recipe.addProperty("type", "tacz:gun_smith_table_crafting");
        return recipe;
    }

    private static JsonObject material(String tag, int count) {
        JsonObject item = new JsonObject();
        item.addProperty("tag", tag);
        JsonObject m = new JsonObject();
        m.add("item", item);
        m.addProperty("count", count);
        return m;
    }

    private static JsonObject tagIngredient(String tag) {
        JsonObject ingredient = new JsonObject();
        ingredient.addProperty("tag", tag);
        return ingredient;
    }

    private static JsonObject itemIngredient(String item) {
        JsonObject ingredient = new JsonObject();
        ingredient.addProperty("item", item);
        return ingredient;
    }

    /**
     * advanced_ammo_workbench 的一个 tab（口径页）：{@code id} 需与该口径配方的 {@code result.group} 一致；
     * {@code name} 取口径展示名（无对应翻译键时按字面渲染）；图标用 {@code tacz:ammo} 物品 + {@code AmmoId} nbt（该口径首个弹种）。
     */
    static void addAmmoTab(JsonArray tabs, String id, String name, String ammoId) {
        JsonObject t = new JsonObject();
        t.addProperty("id", id);
        t.addProperty("name", name);
        t.add("icon", GenerationDialect.ammoIcon(ammoId));
        tabs.add(t);
    }
}
