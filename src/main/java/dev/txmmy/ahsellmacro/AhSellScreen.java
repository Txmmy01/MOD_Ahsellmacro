package dev.txmmy.ahsellmacro;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.math.BigDecimal;

public final class AhSellScreen extends Screen {
    private EditBox itemName;
    private EditBox stackAmount;
    private EditBox price;
    private EditBox delayTicks;
    private EditBox hotbarSlots;

    public AhSellScreen() {
        super(Component.literal("ahsellmacro"));
    }

    @Override
    protected void init() {
        AhSellConfig config = AhSellConfig.load();
        int left = width / 2 - 110;
        int y = height / 2 - 82;

        itemName = field(left, y, "Item (Name oder minecraft:id)", config.itemName); y += 25;
        stackAmount = field(left, y, "Menge pro Verkauf", Integer.toString(config.stackAmount)); y += 25;
        price = field(left, y, "Preis", config.price); y += 25;
        hotbarSlots = field(left, y, "Hotbar-Slots (z.B. 1-3)", config.hotbarSlots); y += 25;
        delayTicks = field(left, y, "Wartezeit (Ticks)", Integer.toString(config.delayTicks)); y += 31;

        addRenderableWidget(Button.builder(Component.literal("Start"), button -> {
            AhSellConfig updated = readConfig();
            if (updated != null) AhSellMod.start(updated);
        }).bounds(left, y, 68, 20).build());
        addRenderableWidget(Button.builder(Component.literal("Stop"), button ->
                AhSellMod.stop("Manuell gestoppt", false)).bounds(left + 74, y, 68, 20).build());
        addRenderableWidget(Button.builder(Component.literal("Speichern"), button -> {
            AhSellConfig updated = readConfig();
            if (updated != null) updated.save();
        }).bounds(left + 148, y, 72, 20).build());
    }

    private EditBox field(int x, int y, String hint, String value) {
        EditBox box = new EditBox(font, x, y, 220, 20, Component.literal(hint));
        box.setHint(Component.literal(hint));
        box.setValue(value == null ? "" : value);
        addRenderableWidget(box);
        return box;
    }

    private AhSellConfig readConfig() {
        try {
            AhSellConfig config = AhSellConfig.load();
            config.itemName = itemName.getValue().trim();
            config.stackAmount = Integer.parseInt(stackAmount.getValue().trim());
            config.price = new BigDecimal(price.getValue().trim()).stripTrailingZeros().toPlainString();
            config.hotbarSlots = hotbarSlots.getValue().trim();
            config.delayTicks = Integer.parseInt(delayTicks.getValue().trim());
            AhSellConfig.parseHotbarSlots(config.hotbarSlots);
            if (config.itemName.isBlank() || config.stackAmount <= 0 || config.delayTicks < 0
                    || new BigDecimal(config.price).signum() <= 0) throw new IllegalArgumentException();
            return config;
        } catch (Exception exception) {
            AhSellMod.stop("Eingaben prüfen: Item, Menge, Preis, Slots und Wartezeit", false);
            return null;
        }
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
        super.extractRenderState(graphics, mouseX, mouseY, delta);
        graphics.centeredText(font, title, width / 2, height / 2 - 108, 0xFFFFFFFF);
        graphics.centeredText(font, Component.literal("O zum Öffnen"), width / 2, height / 2 + 83, 0xFFAAAAAA);
        graphics.centeredText(font, Component.literal(AhSellMod.getStatus()
                + "  |  Verkäufe: " + AhSellMod.getSoldStacks()), width / 2, height / 2 + 98, 0xFFFFFFFF);
    }

    @Override
    public boolean isPauseScreen() { return false; }
}
