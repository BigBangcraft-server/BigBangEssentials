package com.pedrodalben.bigbangessentials.fabric;

import com.pedrodalben.bigbangessentials.economy.gems.shop.GemShopMenu;
import net.fabricmc.fabric.api.screenhandler.v1.ExtendedScreenHandlerFactory;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.MenuType;

/** The client receives only the actions rendered for this menu instance. */
final class GemPresentation implements ExtendedScreenHandlerFactory<CompoundTag> {
    private final GemShopMenu.Panel panel;
    private final MenuType<?> type;
    private GemShopMenu menu;

    private GemPresentation(GemShopMenu.Panel panel, MenuType<?> type) {
        this.panel=panel;
        this.type=type;
    }

    static MenuProvider adapt(GemShopMenu.Panel panel) {
        var type=BuiltInRegistries.MENU.getOptional(ResourceLocation.fromNamespaceAndPath("bigminecraftaddons","service_v1"));
        return type.isPresent() ? new GemPresentation(panel,type.get()) : panel;
    }

    @Override public Component getDisplayName() { return panel.title(); }

    @Override public GemShopMenu createMenu(int id, Inventory inventory, Player player) {
        menu=panel.create(id,type);
        return menu;
    }

    @Override public CompoundTag getScreenOpeningData(ServerPlayer player) {
        var tag=new CompoundTag();
        tag.putString("page","bigmongems:"+panel.page());
        tag.putInt("rows",6);
        var gallery = menu.gallery();
        if (!gallery.isEmpty() && !Boolean.getBoolean("bigbangessentials.gems.legacyUi"))
            tag.put("gem_gallery", gallery);
        tag.putLong("primary",menu.actions());
        tag.putLong("highlighted",menu.highlights());
        tag.putLong("server_time",System.currentTimeMillis());
        tag.putInt("back",45);
        tag.putInt("close",53);
        return tag;
    }
}
