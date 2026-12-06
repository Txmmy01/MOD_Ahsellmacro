package dev.txmmy.ahsellmacro;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Checkbox;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

public final class AhSellScreen extends Screen {
    private EditBox itemName, stackAmount, price, delayTicks, handSlot;
    private Checkbox fillHotbar, stopOnWrongItem;

    public AhSellScreen() { super(Component.literal("ahsellmacro")); }

    @Override
    protected void init() {
        AhSellConfig c = AhSellConfig.load();
        int left = width / 2 - 150;
        int y = height / 2 - 112;
        itemName = field(left, y, "Item Name", c.itemName); y += 25;
        stackAmount = field(left, y, "Stack Anzahl", Integer.toString(c.stackAmount)); y += 25;
        price = field(left, y, "Preis", c.price); y += 25;
        delayTicks = field(left, y, "Delay in Ticks", Integer.toString(c.delayTicks)); y += 25;
        handSlot = field(left, y, "Hand Slot (0-8)", Integer.toString(c.handSlot)); y += 29;
        fillHotbar = Checkbox.builder(Component.literal("Hotbar füllen (nur leere Slots)"), font)
                .pos(left, y).selected(c.fillHotbar).build();
        addRenderableWidget(fillHotbar); y += 22;
        stopOnWrongItem = Checkbox.builder(Component.literal("Stopp bei falschem Item in Hand"), font)
                .pos(left, y).selected(c.stopOnWrongItem).build();
        addRenderableWidget(stopOnWrongItem); y += 28;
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
        EditBox box = new EditBox(font, x, y, 300, 20, Component.literal(label));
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
            c.handSlot = parseInt(handSlot.getValue());
            c.fillHotbar = fillHotbar.selected();
            c.stopOnWrongItem = stopOnWrongItem.selected();
            if (c.stackAmount < 0 || c.delayTicks < 0 || c.handSlot < 0 || c.handSlot > 8)
                throw new IllegalArgumentException();
            return c;
        } catch (Exception e) {
            AhSellMod.stop("Ungültige Eingabe im Menü", false);
            return null;
        }
    }

    private static int parseInt(String value) {
        return value.isBlank() ? 0 : Integer.parseInt(value.trim());
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
        renderBackground(graphics, mouseX, mouseY, delta);
        super.render(graphics, mouseX, mouseY, delta);
        graphics.drawCenteredString(font, title, width / 2, height / 2 - 137, 0xFFFFFF);
        graphics.drawString(font, "Status: " + AhSellMod.getStatus()
                + " | Verkaufte Stacks: " + AhSellMod.getSoldStacks(),
                width / 2 - 150, height / 2 + 119, 0xFFFFFF);
    }

    @Override
    public boolean isPauseScreen() { return false; }
}
