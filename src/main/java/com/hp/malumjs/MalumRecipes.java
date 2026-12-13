package com.hp.malumjs;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.sammy.malum.registry.common.SpiritTypeRegistry;
import dev.latvian.mods.kubejs.item.InputItem;
import dev.latvian.mods.kubejs.recipe.ItemMatch;
import dev.latvian.mods.kubejs.recipe.RecipeJS;
import dev.latvian.mods.kubejs.recipe.ReplacementMatch;
import dev.latvian.mods.kubejs.recipe.component.*;
import dev.latvian.mods.kubejs.recipe.schema.RecipeNamespace;
import dev.latvian.mods.kubejs.recipe.schema.RecipeSchema;

final class MalumRecipes {
    // 灵灾把数量与物品或标签放在同一层，不能使用嵌套的原料格式。
    private static final RecipeComponent<InputItem> COUNTED = new RecipeComponentWithParent<>() {
        @Override
        public RecipeComponent<InputItem> parentComponent() {
            return ItemComponents.INPUT;
        }

        @Override
        public InputItem read(RecipeJS recipe, Object from) {
            if (from instanceof JsonObject json && json.has("ingredient_list")) {
                int count = json.has("count") ? json.get("count").getAsInt() : 1;
                return InputItem.of(json.get("ingredient_list")).withCount(count);
            }
            return recipe.readInputItem(from);
        }

        @Override
        public JsonElement write(RecipeJS recipe, InputItem value) {
            JsonElement ingredient = value.ingredient.toJson();
            if (value.count < 1) throw new IllegalArgumentException("Ingredient count must be positive");
            JsonObject json = ingredient.isJsonArray() ? new JsonObject() : ingredient.getAsJsonObject().deepCopy();
            if (ingredient.isJsonArray()) json.add("ingredient_list", ingredient);
            json.addProperty("count", value.count);
            return json;
        }
    };

    private static final RecipeComponent<InputItem> NODE_RESULT = new RecipeComponentWithParent<>() {
        @Override
        public RecipeComponent<InputItem> parentComponent() {
            return COUNTED;
        }

        @Override
        public ComponentRole role() {
            return ComponentRole.OUTPUT;
        }

        @Override
        public boolean isOutput(RecipeJS recipe, InputItem value, ReplacementMatch match) {
            return match instanceof ItemMatch items && items.contains(value.ingredient);
        }
    };

    static void register(RecipeNamespace malum) {
        var positive = NumberComponent.intRange(1, Integer.MAX_VALUE);
        var spirit = RecipeComponent.builder(
                new StringComponent("Unknown Malum spirit", id -> SpiritTypeRegistry.SPIRITS.containsKey(id)).key("type"),
                positive.key("count").optional(1));
        var output = ItemComponents.OUTPUT.key("output");
        var input = ItemComponents.INPUT.key("input");
        var spirits = spirit.asArray().key("spirits");

        malum.register("spirit_infusion", new RecipeSchema(output, COUNTED.key("input"), spirits,
                COUNTED.asArray().key("extra_items").optional(new InputItem[0]).allowEmpty().alwaysWrite(),
                BooleanComponent.BOOLEAN.key("useNbtFromInput").optional(true)));
        malum.register("spirit_focusing", new RecipeSchema(output, input, spirits,
                positive.key("time"), NumberComponent.INT.key("durabilityCost")));
        malum.register("spirit_repair", new RecipeSchema(
                StringComponent.ID.asArray().key("inputs").allowEmpty(), COUNTED.key("repairMaterial"),
                spirits, NumberComponent.FLOAT.key("durabilityPercentage"),
                StringComponent.ANY.key("itemIdRegex").optional("").allowEmpty().alwaysWrite(),
                StringComponent.ANY.key("modIdRegex").optional("").allowEmpty().alwaysWrite()));
        malum.register("runeworking", new RecipeSchema(output, COUNTED.key("primaryInput"), COUNTED.key("secondaryInput")));
        malum.register("spirit_transmutation", new RecipeSchema(output, input, StringComponent.ANY.key("group").defaultOptional()));
        malum.register("favor_of_the_void", new RecipeSchema(output, input));
        for (String id : new String[]{"node_smelting", "node_blasting"}) {
            malum.register(id, new RecipeSchema(NODE_RESULT.key("result"), ItemComponents.INPUT.key("ingredient"),
                    NumberComponent.FLOAT.key("experience").optional(0f),
                    positive.key("cookingtime").optional(id.equals("node_blasting") ? 100 : 200),
                    StringComponent.ANY.key("group").defaultOptional()));
        }
    }
}
