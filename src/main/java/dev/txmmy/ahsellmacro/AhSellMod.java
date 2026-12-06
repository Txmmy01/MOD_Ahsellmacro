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
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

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

    @Override
    public void onInitializeClient() {
        CONFIG = AhSellConfig.load();
        openMenuKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(
                "key.ahsellmacro.open_menu",
                InputConstants.Type.KEYSYM,
                InputConstants.KEY_O,
                CATEGORY
        ));
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            while (openMenuKey.consumeClick()) {
                if (client.screen == null) client.setScreen(new AhSellScreen());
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
        activeLevel = Minecraft.getInstance().level;
        running = true;
        status = "Läuft";
    }

    public static void stop(String reason, boolean notify) {
        boolean wasRunning = running;
        running = false;
        ticksSinceAction = 0;
        activeLevel = null;
        status = reason;
        Minecraft client = Minecraft.getInstance();
        if (notify && wasRunning && client.player != null) {
            client.player.displayClientMessage(Component.literal("[ahsellmacro] " + reason), false);
        }
    }

    private static void tick(Minecraft client) {
        if (!running) return;
        LocalPlayer player = client.player;
        if (player == null || client.level == null || player.isDeadOrDying()
                || client.level != activeLevel) {
            stop("Automatisch gestoppt (Tod, Disconnect oder Weltwechsel)", false);
            return;
        }

        int amount = CONFIG.stackAmount;
        int price;
        try {
            price = Integer.parseInt(CONFIG.price.trim());
        } catch (Exception exception) {
            stop("Ungültiger Preis", true);
            return;
        }
        if (amount <= 0 || price <= 0 || CONFIG.delayTicks < 0
                || CONFIG.handSlot < 0 || CONFIG.handSlot > 8) {
            stop("Konfiguration ungültig: Anzahl/Preis müssen positiv sein", true);
            return;
        }

        Item target = ItemFinder.getItemFromName(CONFIG.itemName);
        if (target == null) {
            stop("Item nicht gefunden: " + CONFIG.itemName, true);
            return;
        }

        if (ticksSinceAction++ < CONFIG.delayTicks) return;
        int hand = CONFIG.handSlot;
        ItemStack held = player.getInventory().getItem(hand);
        if (!held.isEmpty()) {
            if (held.getItem() != target || held.getCount() != amount) {
                if (CONFIG.stopOnWrongItem) {
                    stop("Falsches Item oder falsche Stackgröße im Verkaufs-Slot", true);
                }
                return;
            }
            player.getInventory().selected = hand;
            player.connection.sendCommand("ah sell " + CONFIG.price.trim());
            soldStacks++;
            ticksSinceAction = 0;
            status = "Verkauft: " + soldStacks;
            return;
        }

        if (CONFIG.fillHotbar) {
            for (int hotbar = 0; hotbar < 9; hotbar++) {
                if (!player.getInventory().getItem(hotbar).isEmpty()) continue;
                for (int inv = 9; inv < 36; inv++) {
                    ItemStack candidate = player.getInventory().getItem(inv);
                    if (candidate.getItem() == target && candidate.getCount() == amount) {
                        client.gameMode.handleInventoryMouseClick(
                                player.inventoryMenu.containerId, inv, hotbar, ClickType.SWAP, player);
                        ticksSinceAction = 0;
                        return;
                    }
                }
            }
        }

        for (int inv = 0; inv < 36; inv++) {
            if (inv == hand) continue;
            ItemStack candidate = player.getInventory().getItem(inv);
            if (candidate.getItem() == target && candidate.getCount() == amount) {
                if (inv < 9 && !player.getInventory().getItem(hand).isEmpty()) return;
                client.gameMode.handleInventoryMouseClick(
                        player.inventoryMenu.containerId, inv, hand, ClickType.SWAP, player);
                player.getInventory().selected = hand;
                ticksSinceAction = 0;
                return;
            }
        }
        stop("Keine passenden Stacks mehr", true);
    }
}
