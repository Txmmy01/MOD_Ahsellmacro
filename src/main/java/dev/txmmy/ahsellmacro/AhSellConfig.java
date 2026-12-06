package dev.txmmy.ahsellmacro;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;
import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;

public final class AhSellConfig {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("ahsell.json");

    public String itemName = "";
    public int stackAmount = 0;
    public String price = "";
    public int delayTicks = 0;

    // 1-based hotbar slots; accepts values such as "1", "1-3" or "1,3,5".
    public String hotbarSlots = "";
    // Kept only to migrate older ahsell.json files (old UI used zero-based slots).
    public int handSlot = 0;

    public boolean fillHotbar = true;
    public boolean stopOnWrongItem = false;

    public static AhSellConfig load() {
        if (!Files.exists(FILE)) {
            AhSellConfig config = new AhSellConfig();
            config.hotbarSlots = "1";
            config.save();
            return config;
        }
        try (Reader reader = Files.newBufferedReader(FILE)) {
            AhSellConfig loaded = GSON.fromJson(reader, AhSellConfig.class);
            if (loaded == null) loaded = new AhSellConfig();
            if (loaded.hotbarSlots == null || loaded.hotbarSlots.isBlank()) {
                loaded.hotbarSlots = Integer.toString(Math.max(0, Math.min(8, loaded.handSlot)) + 1);
            }
            return loaded;
        } catch (Exception exception) {
            AhSellMod.LOGGER.error("Could not load ahsell.json", exception);
            AhSellConfig config = new AhSellConfig();
            config.hotbarSlots = "1";
            return config;
        }
    }

    public static List<Integer> parseHotbarSlots(String input) {
        if (input == null || input.isBlank()) throw new IllegalArgumentException("Slot-Auswahl fehlt");

        LinkedHashSet<Integer> slots = new LinkedHashSet<>();
        for (String part : input.split("[,;]")) {
            String token = part.trim();
            if (token.isEmpty()) throw new IllegalArgumentException("Leerer Slot-Eintrag");

            int dash = token.indexOf('-');
            if (dash >= 0) {
                if (dash != token.lastIndexOf('-')) throw new IllegalArgumentException("Ungültiger Slot-Bereich: " + token);
                int first = Integer.parseInt(token.substring(0, dash).trim());
                int last = Integer.parseInt(token.substring(dash + 1).trim());
                if (first < 1 || last > 9 || first > last)
                    throw new IllegalArgumentException("Slot-Bereich muss zwischen 1 und 9 liegen: " + token);
                for (int slot = first; slot <= last; slot++) slots.add(slot - 1);
            } else {
                int slot = Integer.parseInt(token);
                if (slot < 1 || slot > 9)
                    throw new IllegalArgumentException("Hotbar-Slots müssen zwischen 1 und 9 liegen");
                slots.add(slot - 1);
            }
        }
        if (slots.isEmpty()) throw new IllegalArgumentException("Keine gültigen Slots");
        return new ArrayList<>(slots);
    }

    public void save() {
        try {
            Files.createDirectories(FILE.getParent());
            try (Writer writer = Files.newBufferedWriter(FILE)) {
                GSON.toJson(this, writer);
            }
        } catch (IOException exception) {
            AhSellMod.LOGGER.error("Could not save ahsell.json", exception);
        }
    }
}
