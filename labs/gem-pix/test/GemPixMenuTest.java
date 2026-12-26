package com.pedrodalben.bigbangessentials.economy.gems.pix;

import com.pedrodalben.bigbangessentials.api.permissions.PermissionAPI;
import net.minecraft.SharedConstants;
import net.minecraft.network.protocol.game.ClientboundMapItemDataPacket;
import net.minecraft.server.Bootstrap;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.server.players.PlayerList;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.ItemStack;
import java.nio.file.*;
import java.sql.DriverManager;
import java.time.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class GemPixMenuTest {
    @TempDir Path temp;

    @Test void mockMenu() throws Exception {
        var mock=new Smoke(temp.toString());
        mock.timeout=false;
        try(var table=Files.newBufferedReader(Path.of(System.getProperty("pix.packages")));
            var pix=new Pix(DriverManager.getConnection("jdbc:sqlite::memory:"),new Orders(mock,"123",new byte[32]),
                req->{throw new AssertionError("pending payment");},
                Clock.fixed(Instant.ofEpochSecond(1800000000L),ZoneOffset.UTC),table)) {
            checkout(pix,UUID.randomUUID());
            assertEquals(1,mock.orders.size());
        }
    }

    static void checkout(Pix pix,UUID id) throws Exception {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        var player=mock(ServerPlayer.class);
        var server=mock(MinecraftServer.class);
        var field=ServerPlayer.class.getField("server");
        field.setAccessible(true);
        field.set(player,server);
        player.connection=mock(ServerGamePacketListenerImpl.class);
        when(player.getUUID()).thenReturn(id);
        when(player.isAlive()).thenReturn(true);
        when(player.getOffhandItem()).thenReturn(ItemStack.EMPTY);
        var list=mock(PlayerList.class);
        when(server.getPlayerList()).thenReturn(list);
        when(list.getPlayer(id)).thenReturn(player);
        var inventory=new Inventory(player);
        when(player.getInventory()).thenReturn(inventory);
        doAnswer(call->{call.<Runnable>getArgument(0).run();return null;}).when(server).execute(any(Runnable.class));
        doAnswer(call->{
            player.containerMenu=call.<MenuProvider>getArgument(0).createMenu(1,inventory,player);
            return OptionalInt.of(1);
        }).when(player).openMenu(any(MenuProvider.class));
        doAnswer(call->{player.containerMenu=player.inventoryMenu;return null;}).when(player).closeContainer();
        try(var permissions=mockStatic(PermissionAPI.class)) {
            permissions.when(()->PermissionAPI.hasPermission(id,"bigbangessentials.gems.balance")).thenReturn(true);
            GemPixMenu.installSandbox(new GemPixMenu.Context(pix,Runnable::run));
            GemPixMenu.open(player,"p1",50,990);
            var menu=assertInstanceOf(GemPixMenu.class,player.containerMenu);
            assertTrue(menu.getSlot(21).getItem().getHoverName().getString().contains("R$ 9,90"));
            menu.clicked(21,0,ClickType.PICKUP,mock(ServerPlayer.class));
            assertNull(pix.latest(id));
            menu.clicked(21,0,ClickType.PICKUP,player);
            assertNotNull(pix.latest(id));
            assertEquals("PENDING",pix.latest(id).state());
            assertTrue(menu.getSlot(13).getItem().getHoverName().getString().contains("Pix privado"));
            assertTrue(menu.getSlot(22).getItem().isEmpty(), "history requires its own permission");
            menu.clicked(21,0,ClickType.PICKUP,player);
            assertEquals("PENDING",pix.latest(id).state(), "duplicate confirmation must not cancel");
            menu.clicked(13,0,ClickType.PICKUP,player);
            verify(player.connection).send(any(ClientboundMapItemDataPacket.class));
        } finally {
            GemPixMenu.installSandbox(null);
            PrivatePixMap.clear();
        }
    }
}
