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
    public int stackAmount = 64;
    public String price = "";
    public int delayTicks = 2;
    public String hotbarSlots = "1-3";
    public int handSlot = 0; // legacy config migration
    public boolean fillHotbar = true;
    public boolean stopOnWrongItem = true;
    public boolean allowPartialLastStack = false;

    public static AhSellConfig load() {
        if (!Files.exists(FILE)) {
            AhSellConfig config = new AhSellConfig();
            config.save();
            return config;
        }
        try (Reader reader = Files.newBufferedReader(FILE)) {
            AhSellConfig loaded = GSON.fromJson(reader, AhSellConfig.class);
            if (loaded == null) loaded = new AhSellConfig();
            if (loaded.hotbarSlots == null || loaded.hotbarSlots.isBlank())
                loaded.hotbarSlots = Integer.toString(Math.max(0, Math.min(8, loaded.handSlot)) + 1);
            return loaded;
        } catch (Exception exception) {
            AhSellMod.LOGGER.error("Could not load ahsell.json; preserving the damaged file and recreating defaults", exception);
            try {
                Path backup = FILE.resolveSibling(FILE.getFileName() + ".corrupt");
                Files.copy(FILE, backup, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
                AhSellConfig defaults = new AhSellConfig();
                defaults.save();
                return defaults;
            } catch (IOException backupException) {
                AhSellMod.LOGGER.error("Could not back up damaged ahsell.json", backupException);
                return new AhSellConfig();
            }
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
                if (dash != token.lastIndexOf('-')) throw new IllegalArgumentException("Ungültiger Slot-Bereich");
                int first = Integer.parseInt(token.substring(0, dash).trim());
                int last = Integer.parseInt(token.substring(dash + 1).trim());
                if (first < 1 || last > 9 || first > last)
                    throw new IllegalArgumentException("Slots müssen zwischen 1 und 9 liegen");
                for (int slot = first; slot <= last; slot++) slots.add(slot - 1);
            } else {
                int slot = Integer.parseInt(token);
                if (slot < 1 || slot > 9) throw new IllegalArgumentException("Slots müssen zwischen 1 und 9 liegen");
                slots.add(slot - 1);
            }
        }
        if (slots.isEmpty()) throw new IllegalArgumentException("Keine Slots ausgewählt");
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
