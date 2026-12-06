package dev.txmmy.ahsellmacro;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.network.chat.Component;
import java.util.Locale;

public final class ItemFinder {
    private ItemFinder() {}

    public static Item getItemFromName(String input) {
        if (input == null || input.trim().isEmpty()) return null;
        String name = input.trim();
        if (name.contains(":")) {
            try {
                ResourceLocation id = ResourceLocation.parse(name);
                return BuiltInRegistries.ITEM.containsKey(id) ? BuiltInRegistries.ITEM.getValue(id) : null;
            } catch (Exception ignored) {
                return null;
            }
        }
        String wanted = name.toLowerCase(Locale.ROOT);
        for (Item item : BuiltInRegistries.ITEM) {
            String translated = Component.translatable(item.getDescriptionId()).getString();
            String path = BuiltInRegistries.ITEM.getKey(item).getPath().replace('_', ' ');
            if (translated.trim().toLowerCase(Locale.ROOT).equals(wanted)
                    || path.trim().toLowerCase(Locale.ROOT).equals(wanted)) return item;
        }
        return null;
    }
}
