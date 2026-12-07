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
    private int fieldLeft;
    private int fieldWidth;
    private int firstRowY;
    private int rowStep;
    private int fieldHeight;

    public AhSellScreen() {
        super(Component.literal("ahsellmacro"));
    }

    @Override
    protected void init() {
        AhSellConfig config = AhSellConfig.load();

        // Keep all controls inside the usable screen area, including scaled GUI sizes.
        fieldWidth = Math.max(100, Math.min(300, width - 20));
        fieldLeft = (width - fieldWidth) / 2;
        rowStep = Math.max(22, Math.min(30, (height - 72) / 5));
        fieldHeight = Math.max(14, rowStep - 9);
        firstRowY = Math.max(22, (height - (rowStep * 5 + 42)) / 2);

        itemName = field(0, "Item (Name oder minecraft:id)", config.itemName);
        stackAmount = field(1, "Menge pro Verkauf", Integer.toString(config.stackAmount));
        price = field(2, "Preis", config.price);
        hotbarSlots = field(3, "Hotbar-Slots (z.B. 1-3)", config.hotbarSlots);
        delayTicks = field(4, "Wartezeit (Ticks)", Integer.toString(config.delayTicks));

        int buttonY = firstRowY + rowStep * 5 + 3;
        int buttonGap = 4;
        int buttonWidth = Math.max(30, (fieldWidth - buttonGap * 2) / 3);
        addRenderableWidget(Button.builder(Component.literal("Start"), button -> {
            AhSellConfig updated = readConfig();
            if (updated != null) AhSellMod.start(updated);
        }).bounds(fieldLeft, buttonY, buttonWidth, 20).build());
        addRenderableWidget(Button.builder(Component.literal("Stop"), button ->
                AhSellMod.stop("Manuell gestoppt", false))
                .bounds(fieldLeft + buttonWidth + buttonGap, buttonY, buttonWidth, 20).build());
        addRenderableWidget(Button.builder(Component.literal("Speichern"), button -> {
            AhSellConfig updated = readConfig();
            if (updated != null) updated.save();
        }).bounds(fieldLeft + (buttonWidth + buttonGap) * 2, buttonY, buttonWidth, 20).build());
    }

    private EditBox field(int row, String label, String value) {
        int y = firstRowY + row * rowStep + 9;
        EditBox box = new EditBox(font, fieldLeft, y, fieldWidth, fieldHeight, Component.literal(label));
        box.setMaxLength(128);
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
        graphics.centeredText(font, title, width / 2, 8, 0xFFFFFFFF);
        String[] labels = {
                "Item (Name oder minecraft:id)",
                "Menge pro Verkauf",
                "Preis",
                "Hotbar-Slots (z.B. 1-3)",
                "Wartezeit (Ticks)"
        };
        for (int i = 0; i < labels.length; i++) {
            graphics.text(font, Component.literal(labels[i]), fieldLeft, firstRowY + i * rowStep,
                    0xFFE0E0E0);
        }
        graphics.centeredText(font, Component.literal(AhSellMod.getStatus()
                + "  |  Verkäufe: " + AhSellMod.getSoldStacks()), width / 2, height - 14, 0xFFFFFFFF);
    }

    @Override
    public boolean isPauseScreen() { return false; }
}
