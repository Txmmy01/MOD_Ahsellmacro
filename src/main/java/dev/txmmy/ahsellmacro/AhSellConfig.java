package dev.txmmy.ahsellmacro;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;
import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;

public final class AhSellConfig {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("ahsell.json");
    public String itemName = "";
    public int stackAmount = 0;
    public String price = "";
    public int delayTicks = 0;
    public int handSlot = 0;
    public boolean fillHotbar = false;
    public boolean stopOnWrongItem = false;

    public static AhSellConfig load() {
        if (!Files.exists(FILE)) {
            AhSellConfig config = new AhSellConfig();
            config.save();
            return config;
        }
        try (Reader reader = Files.newBufferedReader(FILE)) {
            AhSellConfig loaded = GSON.fromJson(reader, AhSellConfig.class);
            return loaded == null ? new AhSellConfig() : loaded;
        } catch (Exception exception) {
            AhSellMod.LOGGER.error("Could not load ahsell.json", exception);
            return new AhSellConfig();
        }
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
