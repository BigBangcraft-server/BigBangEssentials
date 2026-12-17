package com.pedrodalben.bigbangessentials.fabric;

import com.pedrodalben.bigbangessentials.menu.model.MenuDefinition;
import com.pedrodalben.bigbangessentials.menu.model.MenuItemDefinition;
import com.pedrodalben.bigbangessentials.menu.neoforge.NeoForgeMenuProvider;
import java.util.ArrayList;
import net.fabricmc.fabric.api.screenhandler.v1.ExtendedScreenHandlerFactory;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.MenuType;

/** Retain the real session, slot overrides and asynchronous pagination of Essentials. */
record PhonePresentation(NeoForgeMenuProvider provider, MenuType<?> type, int rows,
                         long primary, long secondary) implements ExtendedScreenHandlerFactory<CompoundTag> {
    static MenuProvider adapt(NeoForgeMenuProvider provider, MenuDefinition menu) {
        if (menu.size() < 9 || menu.size() > 54 || menu.size() % 9 != 0
                || menu.flags() == null || !menu.flags().preventItemTake()) return provider;
        var type = BuiltInRegistries.MENU.getOptional(
                ResourceLocation.fromNamespaceAndPath("bigminecraftaddons", "service_v1"));
        if (type.isEmpty()) return provider;
        var items = new ArrayList<MenuItemDefinition>();
        menu.pages().values().forEach(page -> items.addAll(page.items().values()));
        var pagination = menu.pagination();
        var dynamic = pagination == null || !pagination.enabled() ? null : pagination.dynamicItemTemplate();
        if (dynamic != null) items.add(dynamic);
        long left = 0, right = 0;
        for (var item : items) {
            var slots = item == dynamic ? pagination.contentSlots() : item.slotBinding().slots();
            long mask = 0;
            for (int slot : slots) if (slot >= 0 && slot < menu.size()) mask |= 1L << slot;
            if (item.closeOnClick() || item.refreshOnClick()) left |= mask;
            for (var action : java.util.stream.Stream.concat(item.actions().stream(), item.denyActions().stream()).toList()) {
                var clicks = action.clicks();
                if (clicks == null || clicks.isEmpty()) left |= mask;
                else for (String click : clicks) {
                    if ("LEFT".equals(click)) left |= mask;
                    else if ("RIGHT".equals(click)) right |= mask;
                    else return provider;
                }
            }
        }
        return new PhonePresentation(provider, type.get(), menu.size() / 9, left, right);
    }

    @Override public Component getDisplayName() { return provider.getDisplayName(); }

    @Override public AbstractContainerMenu createMenu(int id, Inventory inventory, Player player) {
        return provider.createPanel(type, id, inventory);
    }

    @Override public CompoundTag getScreenOpeningData(ServerPlayer player) {
        var data = new CompoundTag();
        data.putString("page", "bigbangessentials:menu");
        data.putInt("rows", rows);
        data.putLong("primary", primary);
        data.putLong("secondary", secondary);
        return data;
    }
}
