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

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

public final class AhSellMod implements ClientModInitializer {
    public static final String MOD_ID = "ahsellmacro";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);
    public static AhSellConfig CONFIG;
    private static KeyMapping openMenuKey;
    private static final KeyMapping.Category CATEGORY =
            KeyMapping.Category.register(Identifier.fromNamespaceAndPath(MOD_ID, "main"));

    private enum Phase { PREPARE, SELL }
    private static boolean running;
    private static int soldStacks;
    private static int ticksSinceAction;
    private static Object activeLevel;
    private static String status = "Gestoppt";

    private static List<Integer> selectedSlots = List.of();
    private static final List<Integer> preparedSlots = new ArrayList<>();
    private static int prepareIndex;
    private static int sellIndex;
    private static Phase phase = Phase.PREPARE;

    // Cursor-based stack assembly state. Every click is sent on a separate tick.
    private static int assemblyDestSlot = -1;
    private static int assemblyTargetCount;
    private static int assemblySourceMenuSlot = -1;

    private static Item resolvedTarget;
    private static boolean sendSellCommandNextTick;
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
        sendSellCommandNextTick = false;
        resolvedTarget = ItemFinder.getItemFromName(CONFIG.itemName);
        pendingSlot = -1;
        pendingItem = null;
        pendingTicks = 0;
        preparedSlots.clear();
        assemblyDestSlot = -1;
        assemblySourceMenuSlot = -1;
        prepareIndex = 0;
        sellIndex = 0;
        phase = Phase.PREPARE;
        try {
            selectedSlots = AhSellConfig.parseHotbarSlots(CONFIG.hotbarSlots);
        } catch (Exception e) {
            selectedSlots = List.of();
        }
        activeLevel = Minecraft.getInstance().level;
        running = true;
        status = "Inventar wird vorbereitet ...";
    }

    public static void stop(String reason, boolean notify) {
        boolean wasRunning = running;
        Minecraft client = Minecraft.getInstance();
        // If a stack is on the cursor, try to put it back into the source slot before stopping.
        if (client.player != null && assemblySourceMenuSlot >= 0
                && !client.player.inventoryMenu.getCarried().isEmpty()) {
            client.gameMode.handleContainerInput(client.player.inventoryMenu.containerId,
                    assemblySourceMenuSlot, 0, ContainerInput.PICKUP, client.player);
        }
        running = false;
        ticksSinceAction = 0;
        awaitingSale = false;
        sendSellCommandNextTick = false;
        pendingSlot = -1;
        pendingItem = null;
        assemblyDestSlot = -1;
        assemblySourceMenuSlot = -1;
        activeLevel = null;
        status = reason;
        if (notify && wasRunning && client.player != null)
            client.player.sendSystemMessage(Component.literal("[ahsellmacro] " + reason));
    }

    private static int menuSlotForInventoryIndex(int inventoryIndex) {
        return inventoryIndex < 9 ? 36 + inventoryIndex : inventoryIndex;
    }

    private static void click(Minecraft client, LocalPlayer player, int menuSlot, int button) {
        client.gameMode.handleContainerInput(player.inventoryMenu.containerId,
                menuSlot, button, ContainerInput.PICKUP, player);
        ticksSinceAction = 0;
    }

    private static boolean isPrepared(int hotbarSlot) {
        return preparedSlots.contains(hotbarSlot);
    }

    // Only sell plain vanilla stacks. Custom names, enchantments, lore and other
    // non-default components must not be silently listed as ordinary items.
    private static boolean isPlainTarget(ItemStack stack, Item target) {
        return !stack.isEmpty() && stack.getItem() == target
                && ItemStack.isSameItemSameComponents(stack, new ItemStack(target));
    }

    private static int countAvailable(LocalPlayer player, Item target, int destinationSlot) {
        int total = 0;
        for (int i = 0; i < 36; i++) {
            if (i == destinationSlot) continue;
            if (i < 9 && isPrepared(i)) continue;
            ItemStack stack = player.getInventory().getItem(i);
            ItemStack destination = destinationSlot >= 0
                    ? player.getInventory().getItem(destinationSlot) : ItemStack.EMPTY;
            if (isPlainTarget(stack, target)
                    && (destination.isEmpty() || ItemStack.isSameItemSameComponents(stack, destination))) {
                total += stack.getCount();
            }
        }
        return total;
    }

    private static int findSource(LocalPlayer player, Item target, int destinationSlot) {
        // Prefer main inventory, then other hotbar slots. Prepared slots are reserved for selling.
        for (int i = 9; i < 36; i++) {
            ItemStack stack = player.getInventory().getItem(i);
            ItemStack destination = player.getInventory().getItem(destinationSlot);
            if (isPlainTarget(stack, target)
                    && (destination.isEmpty() || ItemStack.isSameItemSameComponents(stack, destination))) return i;
        }
        for (int i = 0; i < 9; i++) {
            if (i == destinationSlot || isPrepared(i)) continue;
            ItemStack stack = player.getInventory().getItem(i);
            ItemStack destination = player.getInventory().getItem(destinationSlot);
            if (!stack.isEmpty() && stack.getItem() == target
                    && (destination.isEmpty() || ItemStack.isSameItemSameComponents(stack, destination))) return i;
        }
        return -1;
    }

    private static void finishAssembly(LocalPlayer player) {
        if (!preparedSlots.contains(assemblyDestSlot)) preparedSlots.add(assemblyDestSlot);
        status = "Slot " + (assemblyDestSlot + 1) + " vorbereitet (" + assemblyTargetCount + ")";
        assemblyDestSlot = -1;
        assemblySourceMenuSlot = -1;
        assemblyTargetCount = 0;
        prepareIndex++;
    }

    private static boolean assembleOneClick(Minecraft client, LocalPlayer player, Item target) {
        if (assemblyDestSlot < 0) return false;
        ItemStack cursor = player.inventoryMenu.getCarried();
        ItemStack destination = player.getInventory().getItem(assemblyDestSlot);

        if (!cursor.isEmpty() && !isPlainTarget(cursor, target)) {
            stop("Fremdes Item auf dem Cursor – bitte Inventar prüfen", true);
            return true;
        }

        if (destination.getCount() >= assemblyTargetCount && !cursor.isEmpty() && assemblySourceMenuSlot >= 0) {
            // The requested amount is in the destination; put the unused remainder back.
            click(client, player, assemblySourceMenuSlot, 0);
            assemblySourceMenuSlot = -1;
            return true;
        }
        if (destination.getCount() >= assemblyTargetCount || (cursor.isEmpty() && assemblySourceMenuSlot < 0
                && destination.getCount() > 0 && destination.getItem() != target)) {
            finishAssembly(player);
            return true;
        }

        if (cursor.isEmpty()) {
            if (assemblySourceMenuSlot >= 0) assemblySourceMenuSlot = -1;
            int source = findSource(player, target, assemblyDestSlot);
            if (source < 0) {
                if (destination.getItem() == target && destination.getCount() > 0
                        && CONFIG.allowPartialLastStack) {
                    assemblyTargetCount = destination.getCount();
                    finishAssembly(player);
                } else {
                    assemblyDestSlot = -1;
                    assemblySourceMenuSlot = -1;
                    phase = Phase.SELL;
                    status = "Nicht genug Items für den nächsten vollständigen Stack";
                }
                return true;
            }
            assemblySourceMenuSlot = menuSlotForInventoryIndex(source);
            click(client, player, assemblySourceMenuSlot, 0);
            status = "Nehme Items aus Inventar-Slot " + (source + 1);
            return true;
        }

        if (destination.getCount() < assemblyTargetCount) {
            click(client, player, 36 + assemblyDestSlot, 1); // right click moves exactly one item
            status = "Bereite Hotbar-Slot " + (assemblyDestSlot + 1) + " vor: "
                    + (destination.getCount() + 1) + "/" + assemblyTargetCount;
            return true;
        }

        // Target amount reached; return any remainder to the source slot we picked it up from.
        if (assemblySourceMenuSlot >= 0) {
            click(client, player, assemblySourceMenuSlot, 0);
            assemblySourceMenuSlot = -1;
            return true;
        }
        finishAssembly(player);
        return true;
    }

    private static void tick(Minecraft client) {
        if (!running) return;
        LocalPlayer player = client.player;
        if (player == null || client.level == null || player.isDeadOrDying() || client.level != activeLevel) {
            stop("Automatisch gestoppt (Tod, Disconnect oder Weltwechsel)", false);
            return;
        }

        final int amount;
        final List<Integer> slots;
        try {
            amount = CONFIG.stackAmount;
            BigDecimal price = new BigDecimal(CONFIG.price.trim());
            if (price.signum() <= 0) throw new IllegalArgumentException("Preis muss positiv sein");
            slots = AhSellConfig.parseHotbarSlots(CONFIG.hotbarSlots);
        } catch (Exception exception) {
            stop("Ungültige Eingabe: Preis oder Hotbar-Slots prüfen", true);
            return;
        }
        if (amount <= 0 || CONFIG.delayTicks < 0) {
            stop("Stack-Anzahl muss positiv sein; Delay darf nicht negativ sein", true);
            return;
        }
        Item target = resolvedTarget;
        if (target == null) {
            stop("Item nicht gefunden: " + CONFIG.itemName, true);
            return;
        }
        if (amount > new ItemStack(target).getMaxStackSize()) {
            stop("Die eingestellte Verkaufsmenge überschreitet die maximale Stack-Größe dieses Items", true);
            return;
        }
        if (player.containerMenu != player.inventoryMenu) {
            stop("Anderes Inventar/Bestätigungsfenster geöffnet – sicherheitshalber gestoppt", true);
            return;
        }
        if (!player.inventoryMenu.getCarried().isEmpty() && assemblySourceMenuSlot < 0) {
            stop("Cursor ist nicht leer – bitte erst Cursor-Inhalt ablegen", true);
            return;
        }
        if (ticksSinceAction++ < CONFIG.delayTicks) return;

        if (sendSellCommandNextTick) {
            player.connection.sendCommand("ah sell " + new BigDecimal(CONFIG.price.trim()).stripTrailingZeros().toPlainString());
            sendSellCommandNextTick = false;
            awaitingSale = true;
            pendingTicks = 0;
            status = "Verkaufsbefehl gesendet – warte auf Server-Bestätigung";
            return;
        }

        if (awaitingSale) {
            ItemStack current = player.getInventory().getItem(pendingSlot);
            if (!isPlainTarget(current, pendingItem) || current.getCount() < pendingCount) {
                awaitingSale = false;
                preparedSlots.remove(Integer.valueOf(pendingSlot));
                int oldIndex = selectedSlots.indexOf(pendingSlot);
                prepareIndex = Math.max(0, oldIndex);
                if (!selectedSlots.isEmpty()) sellIndex = (Math.max(0, oldIndex) + 1) % selectedSlots.size();
                phase = Phase.PREPARE;
                pendingSlot = -1;
                pendingItem = null;
                soldStacks++;
                ticksSinceAction = 0;
                status = "Verkauft: " + soldStacks + " – hole Nachschub";
            } else if (++pendingTicks > Math.max(100, CONFIG.delayTicks * 6)) {
                stop("Verkauf nicht bestätigt – Stack blieb unverändert", true);
            } else {
                status = "Warte auf Server-Bestätigung ...";
            }
            return;
        }

        if (assemblyDestSlot >= 0) {
            assembleOneClick(client, player, target);
            return;
        }

        if (phase == Phase.PREPARE) {
            while (prepareIndex < slots.size()) {
                int slot = slots.get(prepareIndex);
                if (isPrepared(slot)) {
                    prepareIndex++;
                    continue;
                }
                ItemStack existing = player.getInventory().getItem(slot);
                if (!existing.isEmpty() && !isPlainTarget(existing, target)) {
                    if (CONFIG.stopOnWrongItem) {
                        stop("Hotbar-Slot " + (slot + 1) + " ist mit einem anderen Item belegt", true);
                        return;
                    }
                    prepareIndex++;
                    continue; // never overwrite an occupied slot
                }
                if (!CONFIG.fillHotbar) {
                    if (isPlainTarget(existing, target) && existing.getCount() == amount) {
                        preparedSlots.add(slot);
                    }
                    prepareIndex++;
                    continue;
                }
                if (existing.getCount() > amount) {
                    // Move the oversized stack into an empty main-inventory slot first.
                    // The configured hotbar slot then becomes the destination for an exact split.
                    int emptyInventorySlot = -1;
                    for (int inventorySlot = 9; inventorySlot < 36; inventorySlot++) {
                        if (player.getInventory().getItem(inventorySlot).isEmpty()) {
                            emptyInventorySlot = inventorySlot;
                            break;
                        }
                    }
                    if (emptyInventorySlot >= 0) {
                        client.gameMode.handleContainerInput(player.inventoryMenu.containerId,
                                emptyInventorySlot, slot, ContainerInput.SWAP, player);
                        ticksSinceAction = 0;
                        status = "Verschiebe großen Stack zum Aufteilen ins Inventar";
                        return;
                    }
                    prepareIndex++;
                    continue;
                }
                if (existing.getCount() == amount) {
                    preparedSlots.add(slot);
                    prepareIndex++;
                    continue;
                }

                int available = countAvailable(player, target, slot);
                int wanted = amount - existing.getCount();
                if (available < wanted && !CONFIG.allowPartialLastStack) {
                    phase = Phase.SELL;
                    break;
                }
                int totalForThisSlot = Math.min(amount, existing.getCount() + available);
                if (totalForThisSlot <= existing.getCount()) {
                    if (existing.getCount() > 0 && CONFIG.allowPartialLastStack) {
                        preparedSlots.add(slot);
                        prepareIndex++;
                        continue;
                    }
                    phase = Phase.SELL;
                    break;
                }
                assemblyDestSlot = slot;
                assemblyTargetCount = totalForThisSlot;
                assemblySourceMenuSlot = -1;
                status = "Verteile Items auf Hotbar-Slot " + (slot + 1);
                return;
            }
            if (prepareIndex >= slots.size()) phase = Phase.SELL;
        }

        if (phase == Phase.SELL) {
            for (int offset = 0; offset < slots.size(); offset++) {
                int slot = slots.get((sellIndex + offset) % slots.size());
                if (!isPrepared(slot)) continue;
                ItemStack stack = player.getInventory().getItem(slot);
                if (!isPlainTarget(stack, target)) {
                    preparedSlots.remove(Integer.valueOf(slot));
                    continue;
                }
                if (stack.getCount() > amount || (!CONFIG.allowPartialLastStack && stack.getCount() != amount)) {
                    preparedSlots.remove(Integer.valueOf(slot));
                    continue;
                }
                player.getInventory().setSelectedSlot(slot);
                pendingSlot = slot;
                pendingItem = target;
                pendingCount = stack.getCount();
                sendSellCommandNextTick = true;
                ticksSinceAction = 0;
                status = "Hotbar-Slot " + (slot + 1) + " ausgewählt – warte vor Verkauf";
                return;
            }

            // No prepared stack remains. Try preparing another configured slot; otherwise finish.
            int remainingItems = countAvailable(player, target, -1);
            boolean canPrepareAnother = remainingItems >= amount
                    || (CONFIG.allowPartialLastStack && remainingItems > 0);
            if (canPrepareAnother && prepareIndex < slots.size()) {
                phase = Phase.PREPARE;
            } else {
                stop("Fertig – keine weitere Verkaufsmenge vorhanden", true);
            }
        }
    }
}
