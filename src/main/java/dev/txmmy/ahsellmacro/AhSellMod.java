package dev.txmmy.ahsellmacro;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.List;

public final class AhSellMod implements ClientModInitializer {
    public static final String MOD_ID = "ahsellmacro";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);
    public static AhSellConfig CONFIG;
    private static KeyMapping openMenuKey;
    private static final KeyMapping.Category CATEGORY =
            KeyMapping.Category.register(Identifier.fromNamespaceAndPath(MOD_ID, "main"));

    private static boolean running;
    private static int soldStacks;
    private static int ticksSinceAction;
    private static Object activeLevel;
    private static String status = "Gestoppt";

    // A sell command is sent only once per stack. We wait for the server to update the slot
    // before counting the sale or moving another stack into that slot.
    private static boolean awaitingSale;
    private static int pendingSlot = -1;
    private static int pendingCount;
    private static Item pendingItem;
    private static int pendingTicks;

    @Override
    public void onInitializeClient() {
        CONFIG = AhSellConfig.load();
        openMenuKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(
                "key.ahsellmacro.open_menu", InputConstants.Type.KEYSYM, InputConstants.KEY_O, CATEGORY));
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            while (openMenuKey.consumeClick()) {
                if (client.gui.screen() == null) client.gui.setScreen(new AhSellScreen());
            }
            tick(client);
        });
    }

    public static boolean isRunning() { return running; }
    public static int getSoldStacks() { return soldStacks; }
    public static String getStatus() { return status; }

    public static void start(AhSellConfig config) {
        CONFIG = config;
        CONFIG.save();
        soldStacks = 0;
        ticksSinceAction = 0;
        awaitingSale = false;
        pendingSlot = -1;
        pendingItem = null;
        pendingTicks = 0;
        activeLevel = Minecraft.getInstance().level;
        running = true;
        status = "Läuft";
    }

    public static void stop(String reason, boolean notify) {
        boolean wasRunning = running;
        running = false;
        ticksSinceAction = 0;
        awaitingSale = false;
        pendingSlot = -1;
        pendingItem = null;
        activeLevel = null;
        status = reason;
        Minecraft client = Minecraft.getInstance();
        if (notify && wasRunning && client.player != null)
            client.player.sendSystemMessage(Component.literal("[ahsellmacro] " + reason));
    }

    private static void tick(Minecraft client) {
        if (!running) return;
        LocalPlayer player = client.player;
        if (player == null || client.level == null || player.isDeadOrDying() || client.level != activeLevel) {
            stop("Automatisch gestoppt (Tod, Disconnect oder Weltwechsel)", false);
            return;
        }

        final int amount;
        final int price;
        final List<Integer> slots;
        try {
            amount = CONFIG.stackAmount;
            price = Integer.parseInt(CONFIG.price.trim());
            slots = AhSellConfig.parseHotbarSlots(CONFIG.hotbarSlots);
        } catch (Exception exception) {
            stop("Ungültige Eingabe: Preis oder Hotbar-Slots prüfen", true);
            return;
        }
        if (amount <= 0 || price <= 0 || CONFIG.delayTicks < 0) {
            stop("Konfiguration ungültig: Anzahl/Preis müssen positiv sein", true);
            return;
        }

        Item target = ItemFinder.getItemFromName(CONFIG.itemName);
        if (target == null) {
            stop("Item nicht gefunden: " + CONFIG.itemName, true);
            return;
        }

        // Wait for server confirmation before attempting another sale.
        if (awaitingSale) {
            ItemStack current = player.getInventory().getItem(pendingSlot);
            if (current.isEmpty() || current.getItem() != pendingItem || current.getCount() < pendingCount) {
                awaitingSale = false;
                pendingSlot = -1;
                pendingItem = null;
                soldStacks++;
                ticksSinceAction = 0;
                status = "Verkauft: " + soldStacks;
                return;
            }
            if (++pendingTicks > Math.max(100, CONFIG.delayTicks * 4)) {
                stop("Verkauf nicht bestätigt – Stack blieb unverändert", true);
            } else {
                status = "Warte auf Server-Bestätigung ...";
            }
            return;
        }

        if (ticksSinceAction++ < CONFIG.delayTicks) return;

        // First sell a complete matching stack already present in one of the selected hotbar slots.
        for (int slot : slots) {
            ItemStack stack = player.getInventory().getItem(slot);
            if (stack.getItem() != target || stack.getCount() != amount) continue;

            player.getInventory().setSelectedSlot(slot);
            player.connection.sendCommand("ah sell " + CONFIG.price.trim());
            awaitingSale = true;
            pendingSlot = slot;
            pendingItem = target;
            pendingCount = stack.getCount();
            pendingTicks = 0;
            ticksSinceAction = 0;
            status = "Verkaufsbefehl gesendet ...";
            return;
        }

        // Never replace an occupied hotbar slot. Refill only an empty selected slot
        // and only with a stack whose count exactly matches the configured amount.
        int emptySelectedSlot = -1;
        for (int slot : slots) {
            if (player.getInventory().getItem(slot).isEmpty()) {
                emptySelectedSlot = slot;
                break;
            }
        }

        if (emptySelectedSlot >= 0) {
            for (int inventorySlot = 9; inventorySlot < 36; inventorySlot++) {
                ItemStack candidate = player.getInventory().getItem(inventorySlot);
                if (candidate.getItem() == target && candidate.getCount() == amount) {
                    client.gameMode.handleContainerInput(
                            player.inventoryMenu.containerId, inventorySlot, emptySelectedSlot,
                            ContainerInput.SWAP, player);
                    player.getInventory().setSelectedSlot(emptySelectedSlot);
                    ticksSinceAction = 0;
                    status = "Nachschub wird in Hotbar-Slot " + (emptySelectedSlot + 1) + " gelegt";
                    return;
                }
            }
        }

        boolean hasOccupiedSelectedSlot = slots.stream()
                .anyMatch(slot -> !player.getInventory().getItem(slot).isEmpty());
        if (hasOccupiedSelectedSlot && !CONFIG.stopOnWrongItem) {
            status = "Warte: ausgewählte Slots sind belegt";
            return;
        }
        stop("Keine passenden vollständigen Stacks mehr in Hotbar oder Inventar", true);
    }
}
