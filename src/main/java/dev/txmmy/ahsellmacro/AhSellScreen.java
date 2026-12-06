package dev.txmmy.ahsellmacro;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Checkbox;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import java.math.BigDecimal;

public final class AhSellScreen extends Screen {
    private EditBox itemName, stackAmount, price, delayTicks, hotbarSlots;
    private Checkbox stopOnWrongItem, allowPartialLastStack, fillHotbar;

    public AhSellScreen() { super(Component.literal("ahsellmacro")); }

    @Override
    protected void init() {
        AhSellConfig c = AhSellConfig.load();
        int left = width / 2 - 150;
        int y = height / 2 - 130;
        itemName = field(left, y, "Item Name", c.itemName); y += 22;
        stackAmount = field(left, y, "Verkaufsmenge pro Stack", Integer.toString(c.stackAmount)); y += 22;
        price = field(left, y, "Preis", c.price); y += 22;
        delayTicks = field(left, y, "Delay in Ticks", Integer.toString(c.delayTicks)); y += 22;
        hotbarSlots = field(left, y, "Hotbar-Slots (z.B. 1-3 oder 1,3,5)",
                c.hotbarSlots == null || c.hotbarSlots.isBlank() ? "1-3" : c.hotbarSlots);
        y += 23;

        fillHotbar = Checkbox.builder(Component.literal("Hotbar automatisch aus Inventar auffüllen"), font)
                .pos(left, y).selected(c.fillHotbar).build();
        addRenderableWidget(fillHotbar);
        y += 21;

        stopOnWrongItem = Checkbox.builder(Component.literal("Bei fremdem Item im Ziel-Slot stoppen"), font)
                .pos(left, y).selected(c.stopOnWrongItem).build();
        addRenderableWidget(stopOnWrongItem);
        y += 21;
        allowPartialLastStack = Checkbox.builder(Component.literal("Letzten unvollständigen Stack verkaufen"), font)
                .pos(left, y).selected(c.allowPartialLastStack).build();
        addRenderableWidget(allowPartialLastStack);
        y += 24;

        addRenderableWidget(Button.builder(Component.literal("START"), b -> {
            AhSellConfig updated = readConfig();
            if (updated != null) AhSellMod.start(updated);
        }).bounds(left, y, 95, 20).build());
        addRenderableWidget(Button.builder(Component.literal("STOPP"), b ->
                AhSellMod.stop("Manuell gestoppt", false)).bounds(left + 105, y, 95, 20).build());
        addRenderableWidget(Button.builder(Component.literal("Speichern"), b -> {
            AhSellConfig updated = readConfig();
            if (updated != null) updated.save();
        }).bounds(left + 210, y, 90, 20).build());
    }

    private EditBox field(int x, int y, String label, String value) {
        EditBox box = new EditBox(font, x, y, 300, 18, Component.literal(label));
        box.setHint(Component.literal(label));
        box.setValue(value);
        addRenderableWidget(box);
        return box;
    }

    private AhSellConfig readConfig() {
        try {
            AhSellConfig c = new AhSellConfig();
            c.itemName = itemName.getValue().trim();
            c.stackAmount = parseInt(stackAmount.getValue());
            c.price = price.getValue().trim();
            c.delayTicks = parseInt(delayTicks.getValue());
            c.hotbarSlots = hotbarSlots.getValue().trim();
            AhSellConfig.parseHotbarSlots(c.hotbarSlots);
            c.fillHotbar = fillHotbar.selected();
            c.stopOnWrongItem = stopOnWrongItem.selected();
            c.allowPartialLastStack = allowPartialLastStack.selected();
            if (c.stackAmount <= 0 || c.delayTicks < 0 || new BigDecimal(c.price).signum() <= 0)
                throw new IllegalArgumentException();
            return c;
        } catch (Exception e) {
            AhSellMod.stop("Eingaben prüfen: Menge/Preis > 0, Delay >= 0, Slots 1-9", false);
            return null;
        }
    }

    private static int parseInt(String value) {
        return value.isBlank() ? 0 : Integer.parseInt(value.trim());
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
        super.extractRenderState(graphics, mouseX, mouseY, delta);
        graphics.centeredText(font, title, width / 2, height / 2 - 151, 0xFFFFFFFF);
        graphics.text(font, Component.literal("Status: " + AhSellMod.getStatus()
                + " | Verkaufte Stacks: " + AhSellMod.getSoldStacks()),
                width / 2 - 150, height / 2 + 124, 0xFFFFFFFF);
    }

    @Override
    public boolean isPauseScreen() { return false; }
}
