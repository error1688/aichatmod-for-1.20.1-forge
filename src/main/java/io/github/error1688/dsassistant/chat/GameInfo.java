package io.github.error1688.dsassistant.chat;

import net.minecraft.client.Minecraft;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.*;
import java.util.*;
import java.util.stream.Collectors;

public final class GameInfo {
    private GameInfo() {}

    public static void item() {
        var stack = Minecraft.getInstance().player.getMainHandItem();
        if (stack.isEmpty()) { AiReplySender.notice("请先在主手拿一件物品"); return; }
        String info = stack.getItem().getDescription().getString() + " (" + BuiltInRegistries.ITEM.getKey(stack.getItem()) + ")";
        AiReplySender.notice(info + " × " + stack.getCount());
        Assistant.INSTANCE.request(ReplyCoordinator.Target.SELF, "请解释这个物品的用途和使用方法：" + info,
                ReplyCoordinator.Kind.ASK);
    }

    public static void recipe(String query) {
        var mc = Minecraft.getInstance();
        var held = mc.player.getMainHandItem();
        if (query.isBlank() && held.isEmpty()) {
            AiReplySender.notice("请手持目标物品，或输入 /dsassistant recipe minecraft:chest");
            return;
        }
        ResourceLocation id = query.isBlank() ? BuiltInRegistries.ITEM.getKey(held.getItem()) : ResourceLocation.tryParse(query);
        var access = mc.level.registryAccess();
        int shown = 0;
        for (Recipe<?> recipe : mc.level.getRecipeManager().getRecipes()) {
            try {
                if (recipe.isSpecial()) continue;
                ItemStack result = recipe.getResultItem(access);
                if (result.isEmpty()) continue;
                String name = result.getHoverName().getString();
                if (!BuiltInRegistries.ITEM.getKey(result.getItem()).equals(id) && !name.equalsIgnoreCase(query)) continue;
                var slots = recipe.getIngredients();
                if (slots.isEmpty()) continue;
                int width = recipe instanceof ShapedRecipe shaped ? shaped.getWidth() : 0;
                StringBuilder text = new StringBuilder(name).append(" × ").append(result.getCount())
                        .append("  ·  ").append(recipe.getType()).append("  ").append(recipe.getId());
                for (int i = 0; i < slots.size(); i++) {
                    boolean newRow = i == 0 || width > 0 && i % width == 0;
                    text.append(newRow ? "\n" : " | ").append(ingredient(slots.get(i)));
                }
                AiReplySender.notice(text.toString());
                if (++shown >= 5) break;
            } catch (RuntimeException unsupported) {
                // 个别模组的动态配方需要专用容器，继续查找其余静态配方。
            }
        }
        if (shown == 0) AiReplySender.notice("当前世界没有可显示的静态配方，请核对物品 ID 或完整名称");
    }

    private static String ingredient(Ingredient ingredient) {
        if (ingredient.isEmpty()) return "空";
        var items = ingredient.getItems();
        if (items.length == 0) return "特殊材料";
        String names = Arrays.stream(items).limit(3).map(item -> item.getHoverName().getString())
                .collect(Collectors.joining("/"));
        return items.length > 3 ? names + "等" : names;
    }
}
