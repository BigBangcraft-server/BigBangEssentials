package com.pedrodalben.bigbangessentials.fabric;

import com.pedrodalben.bigbangessentials.crates.menu.AbstractCrateMenu;
import net.fabricmc.fabric.api.screenhandler.v1.ExtendedScreenHandlerFactory;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.MenuType;

/** Display-only editor actions. Reward inventory editing retains its native slots. */
final class EditorPresentation implements AbstractCrateMenu.Presentation {
    @Override public MenuType<?> type(MenuType<?> fallback) {
        return BuiltInRegistries.MENU.getOptional(
                ResourceLocation.fromNamespaceAndPath("bigminecraftaddons", "service_v1")).orElse(fallback);
    }

    @Override public MenuProvider wrap(SimpleMenuProvider provider) {
        if (type(null) == null) return provider;
        return new ExtendedScreenHandlerFactory<CompoundTag>() {
            private AbstractCrateMenu panel;

            @Override public Component getDisplayName() { return provider.getDisplayName(); }

            @Override public AbstractContainerMenu createMenu(int id, Inventory inventory, Player player) {
                panel = (AbstractCrateMenu) provider.createMenu(id, inventory, player);
                return panel;
            }

            @Override public CompoundTag getScreenOpeningData(ServerPlayer player) {
                var data = new CompoundTag();
                data.putString("page", "bigbangessentials:editor");
                data.putInt("rows", (panel.slots.size() - 36) / 9);
                data.putLong("primary", panel.displayButtons());
                return data;
            }
        };
    }
}
