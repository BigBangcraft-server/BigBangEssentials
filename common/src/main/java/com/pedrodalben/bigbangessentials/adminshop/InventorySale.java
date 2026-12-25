package com.pedrodalben.bigbangessentials.adminshop;

import com.pedrodalben.bigbangessentials.api.permissions.PermissionAPI;
import com.pedrodalben.bigbangessentials.config.ConfigManager;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ItemStack;

import java.math.BigDecimal;
import java.util.*;
import java.util.function.Predicate;

/** Immutable quote. No stack or player references survive the menu render. */
record InventorySale(List<Line> lines) {
    InventorySale { lines = List.copyOf(lines); }

    record Line(String product, String item, String name, int available, int count, int batch, BigDecimal unit,
                int scale, java.math.RoundingMode rounding) {
        BigDecimal total() {
            int full = count / batch;
            return amount(batch).multiply(BigDecimal.valueOf(full)).add(amount(count % batch));
        }

        BigDecimal amount(int quantity) {
            return unit.multiply(BigDecimal.valueOf(quantity))
                    .setScale(scale, rounding);
        }

        Line after(int sold) {
            return new Line(product, item, name, available - sold, count - sold, batch, unit, scale, rounding);
        }
    }

    int count() { return lines.stream().mapToInt(Line::count).sum(); }
    BigDecimal total() { return lines.stream().map(Line::total).reduce(BigDecimal.ZERO, BigDecimal::add); }

    InventorySale toggle(InventorySale selection, String product) {
        return new InventorySale(lines.stream()
                .filter(line -> selection.lines.contains(line) != line.product.equals(product)).toList());
    }

    static boolean allowed(ServerPlayer player) {
        return player != null && PermissionAPI.hasPermission(player.getUUID(),
                AdminShopTransactionService.currencyPermission("money"));
    }

    static boolean online(ServerPlayer p) {
        return p.isAlive() && !p.isRemoved() && p.connection != null && p.connection.isAcceptingMessages()
                && p.server.getPlayerList().getPlayer(p.getUUID()) == p;
    }

    static boolean plain(ItemStack stack) {
        if (stack.isEmpty() || stack.getItem() instanceof ArmorItem || !stack.getComponentsPatch().isEmpty()
                || stack.getCount() > stack.getMaxStackSize()) return false;
        String path = BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath();
        return !path.contains("backpack") && !path.endsWith("shulker_box") && !path.equals("bundle")
                && ItemStack.isSameItemSameComponents(stack, new ItemStack(stack.getItem()));
    }

    static InventorySale quote(ServerPlayer player) {
        var manager = AdminShopManager.getInstance();
        if (!allowed(player) || manager.getStateStatus() != AdminShopManager.StateStatus.READY) return new InventorySale(List.of());
        var config = manager.config();
        String storeId = config.findStoreId("money");
        var store = config.stores.get(storeId);
        if (store == null || !"money".equals(store.currency)) return new InventorySale(List.of());
        Map<String, Integer> counts = new LinkedHashMap<>();
        for (ItemStack stack : player.getInventory().items) {
            if (plain(stack)) counts.merge(BuiltInRegistries.ITEM.getKey(stack.getItem()).toString(), stack.getCount(), Integer::sum);
        }
        Map<String, Line> offers = new HashMap<>();
        Set<String> ambiguous = new HashSet<>();
        for (var product : store.products) {
            if (product == null || product.id == null || product.category == null || !counts.containsKey(product.itemId) || config.product(product.id) != product
                    || !store.categories.contains(product.category) || config.category(product.category) == null) continue;
            Line line = offer(product, counts.get(product.itemId),
                    manager.state.limits.getOrDefault(player.getUUID() + ":" + product.id, 0L),
                    node -> PermissionAPI.hasPermission(player.getUUID(), node));
            if (line == null) continue;
            ItemStack sample = product.stack(1);
            if (!plain(sample) || !product.itemId.equals(BuiltInRegistries.ITEM.getKey(sample.getItem()).toString())) continue;
            if (offers.putIfAbsent(line.item, line) != null) ambiguous.add(line.item);
        }
        return new InventorySale(counts.keySet().stream().filter(id -> !ambiguous.contains(id))
                .map(offers::get).filter(Objects::nonNull).toList());
    }

    static Line offer(AdminShopConfig.Product p, int available, long used, Predicate<String> permission) {
        if (!p.sellEnabled || p.isCommand() || p.item != null || p.itemId == null || p.maxQuantity <= 0
                || p.sellPrice == null || p.sellPrice.signum() <= 0 || available <= 0 || used < 0
                || p.permission != null && !p.permission.isBlank() && !permission.test(p.permission)) return null;
        int amount = p.limit < 0 ? available : (int) Math.min(available, Math.max(0, p.limit - used));
        // Demand changes after a transaction, so only quote one batch for dynamic products.
        if (p.dynamic != null && p.dynamic.enabled) amount = Math.min(amount, p.maxQuantity);
        if (amount == 0) return null;
        BigDecimal price = AdminShopTransactionService.price(p, false, p.id);
        Line line = new Line(p.id, p.itemId, p.displayName == null ? p.itemId : p.displayName,
                available, amount, p.maxQuantity, price, ConfigManager.getEconomyCurrencyScale(), ConfigManager.getEconomyRoundingMode());
        return price.signum() > 0 && line.amount(1).signum() > 0 ? line : null;
    }
}
