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
    private static int assemblyDestSlot = -1;
    private static int assemblyTargetCount;
    private static int assemblySourceMenuSlot = -1;
    private static Item resolvedTarget;
    private static boolean sendSellCommandNextTick;
    private static boolean awaitingSale;
    private static int pendingSlot = -1;
    private static int pendingCount;
    private static int pendingTotalCount;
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
        Minecraft client = Minecraft.getInstance();
        if (running) {
            status = "Makro läuft bereits – zuerst stoppen";
            return;
        }
        if (client.player == null || client.level == null) {
            status = "Start nur in einer geladenen Welt möglich";
            return;
        }
        if (!client.player.inventoryMenu.getCarried().isEmpty()) {
            status = "Start verweigert: Cursor ist nicht leer";
            return;
        }
        final List<Integer> validatedSlots;
        try {
            validatedSlots = AhSellConfig.parseHotbarSlots(config.hotbarSlots);
            if (config.itemName == null || config.itemName.isBlank()
                    || config.stackAmount <= 0 || config.delayTicks < 0
                    || config.price == null || new BigDecimal(config.price.trim()).signum() <= 0) {
                throw new IllegalArgumentException("Invalid configuration");
            }
        } catch (Exception exception) {
            status = "Ungültige Einstellungen – Eingaben prüfen";
            return;
        }
        Item validatedTarget = ItemFinder.getItemFromName(config.itemName);
        if (validatedTarget == null) {
            status = "Item nicht gefunden: " + config.itemName;
            return;
        }
        CONFIG = config;
        CONFIG.save();
        soldStacks = 0;
        ticksSinceAction = 0;
        awaitingSale = false;
        sendSellCommandNextTick = false;
        resolvedTarget = ItemFinder.getItemFromName(CONFIG.itemName);
        pendingSlot = -1;
        pendingItem = null;
        pendingTotalCount = 0;
        pendingTicks = 0;
        preparedSlots.clear();
        assemblyDestSlot = -1;
        assemblySourceMenuSlot = -1;
        prepareIndex = 0;
        sellIndex = 0;
        phase = Phase.PREPARE;
        selectedSlots = validatedSlots;
        activeLevel = client.level;
        running = true;
        status = "Inventar wird vorbereitet ...";
    }

    public static void stop(String reason, boolean notify) {
        boolean wasRunning = running;
        Minecraft client = Minecraft.getInstance();
        if (client.player != null && client.gameMode != null
                && !client.player.containerMenu.getCarried().isEmpty()) {
            // Only click inventory-menu slots when that menu is actually open. Slot indices
            // differ for chests and other containers, so guessing here could move/overwrite items.
            if (client.player.containerMenu == client.player.inventoryMenu) {
                int returnMenuSlot = -1;
                if (assemblySourceMenuSlot >= 0
                        && client.player.inventoryMenu.getSlot(assemblySourceMenuSlot).getItem().isEmpty()) {
                    returnMenuSlot = assemblySourceMenuSlot;
                } else {
                    for (int inventoryIndex = 0; inventoryIndex < 36; inventoryIndex++) {
                        int candidate = menuSlotForInventoryIndex(inventoryIndex);
                        if (client.player.inventoryMenu.getSlot(candidate).getItem().isEmpty()) {
                            returnMenuSlot = candidate;
                            break;
                        }
                    }
                }
                if (returnMenuSlot >= 0) {
                    client.gameMode.handleContainerInput(client.player.inventoryMenu.containerId,
                            returnMenuSlot, 0, ContainerInput.PICKUP, client.player);
                } else {
                    LOGGER.error("No empty inventory slot available; cursor stack was left untouched");
                }
            } else {
                LOGGER.warn("Macro stopped while another container was open; cursor stack was left untouched. Place it manually.");
                reason += " – Cursor-Stack bitte manuell ablegen";
            }
        }
        running = false;
        ticksSinceAction = 0;
        awaitingSale = false;
        sendSellCommandNextTick = false;
        pendingSlot = -1;
        pendingItem = null;
        pendingTotalCount = 0;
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

    private static boolean isPrepared(int hotbarSlot) { return preparedSlots.contains(hotbarSlot); }

    // Only default, unmodified item stacks are eligible for sale.
    private static boolean isPlainTarget(ItemStack stack, Item target) {
        return !stack.isEmpty() && stack.getItem() == target
                && ItemStack.isSameItemSameComponents(stack, new ItemStack(target));
    }

    private static int countPlainTarget(LocalPlayer player, Item target) {
        int total = 0;
        for (int i = 0; i < 36; i++) {
            ItemStack stack = player.getInventory().getItem(i);
            if (isPlainTarget(stack, target)) total += stack.getCount();
        }
        return total;
    }

    private static int countAvailable(LocalPlayer player, Item target, int destinationSlot) {
        int total = 0;
        for (int i = 0; i < 36; i++) {
            if (i == destinationSlot || (i < 9 && isPrepared(i))) continue;
            ItemStack stack = player.getInventory().getItem(i);
            ItemStack destination = destinationSlot >= 0
                    ? player.getInventory().getItem(destinationSlot) : ItemStack.EMPTY;
            if (isPlainTarget(stack, target)
                    && (destination.isEmpty() || ItemStack.isSameItemSameComponents(stack, destination)))
                total += stack.getCount();
        }
        return total;
    }

    private static int findSource(LocalPlayer player, Item target, int destinationSlot) {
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
            if (isPlainTarget(stack, target)
                    && (destination.isEmpty() || ItemStack.isSameItemSameComponents(stack, destination))) return i;
        }
        return -1;
    }

    private static void finishAssembly(LocalPlayer player) {
        if (!preparedSlots.contains(assemblyDestSlot)) preparedSlots.add(assemblyDestSlot);
        status = "Slot " + (assemblyDestSlot + 1) + " bereit (" + assemblyTargetCount + ")";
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
            stop("Fremdes Item auf dem Cursor – Inventar prüfen", true);
            return true;
        }
        if (destination.getCount() >= assemblyTargetCount && !cursor.isEmpty() && assemblySourceMenuSlot >= 0) {
            click(client, player, assemblySourceMenuSlot, 0);
            assemblySourceMenuSlot = -1;
            return true;
        }
        if (destination.getCount() >= assemblyTargetCount) {
            finishAssembly(player);
            return true;
        }

        if (cursor.isEmpty()) {
            assemblySourceMenuSlot = -1;
            int source = findSource(player, target, assemblyDestSlot);
            if (source < 0) {
                if (isPlainTarget(destination, target) && CONFIG.allowPartialLastStack) {
                    assemblyTargetCount = destination.getCount();
                    finishAssembly(player);
                } else {
                    assemblyDestSlot = -1;
                    assemblySourceMenuSlot = -1;
                    phase = Phase.SELL;
                    status = "Nicht genug Items für einen vollständigen Stack";
                }
                return true;
            }
            assemblySourceMenuSlot = menuSlotForInventoryIndex(source);
            click(client, player, assemblySourceMenuSlot, 0);
            status = "Inventar wird sortiert ...";
            return true;
        }
        if (destination.getCount() < assemblyTargetCount) {
            click(client, player, 36 + assemblyDestSlot, 1);
            status = "Hotbar wird aufgefüllt ...";
            return true;
        }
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
        final BigDecimal price;
        try {
            amount = CONFIG.stackAmount;
            price = new BigDecimal(CONFIG.price.trim());
            if (price.signum() <= 0) throw new IllegalArgumentException();
            slots = AhSellConfig.parseHotbarSlots(CONFIG.hotbarSlots);
        } catch (Exception exception) {
            stop("Ungültige Eingabe – Preis und Slots prüfen", true);
            return;
        }
        if (amount <= 0 || CONFIG.delayTicks < 0) {
            stop("Menge muss positiv sein; Delay darf nicht negativ sein", true);
            return;
        }
        Item target = resolvedTarget;
        if (target == null) {
            stop("Item nicht gefunden: " + CONFIG.itemName, true);
            return;
        }
        if (amount > new ItemStack(target).getMaxStackSize()) {
            stop("Verkaufsmenge überschreitet die maximale Stack-Größe", true);
            return;
        }
        if (player.containerMenu != player.inventoryMenu) {
            stop("Anderes Inventar oder Bestätigungsfenster geöffnet – gestoppt", true);
            return;
        }
        if (!player.inventoryMenu.getCarried().isEmpty() && assemblySourceMenuSlot < 0) {
            stop("Cursor ist nicht leer – bitte Inhalt ablegen", true);
            return;
        }
        if (ticksSinceAction++ < CONFIG.delayTicks) return;

        // Slot selection is sent first; command is deliberately delayed until a later tick.
        if (sendSellCommandNextTick) {
            player.connection.sendCommand("ah sell " + price.stripTrailingZeros().toPlainString());
            sendSellCommandNextTick = false;
            awaitingSale = true;
            pendingTicks = 0;
            status = "Warte auf Verkaufsbestätigung ...";
            return;
        }

        if (awaitingSale) {
            ItemStack current = player.getInventory().getItem(pendingSlot);
            int currentTotalCount = countPlainTarget(player, pendingItem);
            int slotCountNow = isPlainTarget(current, pendingItem) ? current.getCount() : 0;
            int selectedSlotDecrease = pendingCount - slotCountNow;
            int inventoryTotalDecrease = pendingTotalCount - currentTotalCount;

            // Confirm only when the selected stack itself decreased AND the inventory-wide
            // decrease accounts for at least that same amount. A different stack disappearing
            // must never be mistaken for this sale.
            if (selectedSlotDecrease > 0 && inventoryTotalDecrease >= selectedSlotDecrease) {
                awaitingSale = false;
                preparedSlots.remove(Integer.valueOf(pendingSlot));
                int oldIndex = selectedSlots.indexOf(pendingSlot);
                prepareIndex = Math.max(0, oldIndex);
                if (!selectedSlots.isEmpty()) sellIndex = (Math.max(0, oldIndex) + 1) % selectedSlots.size();
                phase = Phase.PREPARE;
                pendingSlot = -1;
                pendingItem = null;
                pendingTotalCount = 0;
                soldStacks++;
                ticksSinceAction = 0;
                status = "Verkauft: " + soldStacks;
            } else if (++pendingTicks > Math.max(200, CONFIG.delayTicks * 10)) {
                stop("Verkauf nicht eindeutig bestätigt – Inventar prüfen", true);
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
                if (isPrepared(slot)) { prepareIndex++; continue; }
                ItemStack existing = player.getInventory().getItem(slot);
                if (!existing.isEmpty() && !isPlainTarget(existing, target)) {
                    if (CONFIG.stopOnWrongItem) {
                        stop("Hotbar-Slot " + (slot + 1) + " ist belegt", true);
                        return;
                    }
                    prepareIndex++;
                    continue;
                }
                if (!CONFIG.fillHotbar) {
                    if (isPlainTarget(existing, target)
                            && (existing.getCount() == amount
                            || (CONFIG.allowPartialLastStack && existing.getCount() > 0))) {
                        preparedSlots.add(slot);
                    }
                    prepareIndex++;
                    continue;
                }
                if (existing.getCount() > amount) {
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
                        status = "Stack wird zum Aufteilen verschoben";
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
                status = "Hotbar wird vorbereitet ...";
                return;
            }
            if (prepareIndex >= slots.size()) phase = Phase.SELL;
        }

        if (phase == Phase.SELL) {
            for (int offset = 0; offset < slots.size(); offset++) {
                int slot = slots.get((sellIndex + offset) % slots.size());
                if (!isPrepared(slot)) continue;
                ItemStack stack = player.getInventory().getItem(slot);
                if (!isPlainTarget(stack, target)) { preparedSlots.remove(Integer.valueOf(slot)); continue; }
                if (stack.getCount() > amount || (!CONFIG.allowPartialLastStack && stack.getCount() != amount)) {
                    preparedSlots.remove(Integer.valueOf(slot));
                    continue;
                }
                player.getInventory().setSelectedSlot(slot);
                pendingSlot = slot;
                pendingItem = target;
                pendingCount = stack.getCount();
                pendingTotalCount = countPlainTarget(player, target);
                sendSellCommandNextTick = true;
                ticksSinceAction = 0;
                status = "Slot " + (slot + 1) + " ausgewählt ...";
                return;
            }
            int remainingItems = countAvailable(player, target, -1);
            boolean canPrepareAnother = remainingItems >= amount || (CONFIG.allowPartialLastStack && remainingItems > 0);
            if (canPrepareAnother && prepareIndex < slots.size()) phase = Phase.PREPARE;
            else stop("Fertig – keine weitere Verkaufsmenge vorhanden", true);
        }
    }
}
