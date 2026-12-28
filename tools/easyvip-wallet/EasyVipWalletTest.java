package br.com.pedrodalben.easyvip.webstore;

import br.com.pedrodalben.easyvip.command.ShopCommands;
import br.com.pedrodalben.easyvip.config.EasyVipConfig;
import br.com.pedrodalben.easyvip.persistence.SqlDatabaseManager;
import com.google.gson.*;
import com.pedrodalben.bigbangessentials.api.permissions.PermissionAPI;
import com.pedrodalben.bigbangessentials.database.*;
import com.pedrodalben.bigbangessentials.economy.gems.config.GemConfig;
import com.pedrodalben.bigbangessentials.economy.gems.domain.GemBalanceView;
import com.pedrodalben.bigbangessentials.economy.gems.manager.GemsManager;
import com.pedrodalben.bigbangessentials.economy.gems.service.DatabaseGemsService;
import com.pedrodalben.bigbangessentials.util.ResourceUtil;
import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.ClickType;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class EasyVipWalletTest {
    @TempDir Path temp;
    private static final String SKU="bmc_gems_v1_50_990";
    private final UUID buyer=UUID.randomUUID();
    private final String order=UUID.randomUUID().toString(),line=UUID.randomUUID().toString();
    private final JsonObject purchase=new JsonObject();
    private final AtomicInteger creations=new AtomicInteger(),maps=new AtomicInteger();
    private String[] confirm;
    private static String path(String op) { return "/api/v1/minecraft/shop/"+op; }

    private JsonObject shop(String url,JsonObject body) {
        assertEquals("bigmoncraft",body.get("server_id").getAsString());
        assertTrue(body.getAsJsonArray("supported_skus").contains(new JsonPrimitive(SKU)));
        if (url.equals(path("catalog"))) return JsonParser.parseString("""
            {"catalog_revision":"fixture","payment_channels":["pix"],"legal_documents":[{"id":1}],
             "products":[{"sku":"bmc_gems_v1_50_990","price_cents":990,"name":"50 gemas",
             "currency":"BRL","delivery_mode":"activation_key"}]}
            """).getAsJsonObject();
        if (url.equals(path("checkouts"))) {
            assertEquals("pix",body.get("channel").getAsString());
            assertEquals(SKU,body.get("sku").getAsString());
            assertEquals(buyer.toString(),body.get("minecraft_uuid").getAsString());
            assertEquals(1,body.getAsJsonArray("accepted_legal_document_ids").size());
            creations.incrementAndGet();
            for(String field:List.of("sku","request_id","minecraft_uuid","channel","server_id")) purchase.add(field,body.get(field));
            purchase.addProperty("order_id",order); purchase.addProperty("order_number","BBS-1");
            purchase.addProperty("attempt_id",UUID.randomUUID().toString());
            purchase.addProperty("expires_at",java.time.Instant.now().plusSeconds(600).toString());
            purchase.addProperty("status","pending_payment"); purchase.addProperty("preference_state","ready");
            purchase.addProperty("currency","BRL");purchase.addProperty("amount_cents",990); purchase.addProperty("pix_ready",true);
            purchase.addProperty("email_sent",false); purchase.add("items",new JsonArray());
            return purchase.deepCopy();
        }
        if (url.equals(path("pix"))) {
            var bitmap=purchase.deepCopy();
            bitmap.addProperty("map_bits",Base64.getEncoder().encodeToString(new byte[2048]));
            return bitmap;
        }
        var result=new JsonObject();
        if (url.equals(path("sync"))) result.add("revocations",new JsonArray());
        else {
            assertEquals(path("purchases/query"),url);
            var items=new JsonArray();items.add(purchase.deepCopy());result.add("purchases",items);
        }
        return result;
    }

    private void menu(ServerPlayer player,ShopService.Audience audience) throws Exception {
        String prefix="com.pedrodalben.bigbangessentials.economy.gems.shop.";
        var config=Class.forName(prefix+"StoreOffers").getDeclaredMethod("load");
        var view=Class.forName(prefix+"GemShopMenu$View").getDeclaredConstructors()[0];
        var home=view.getDeclaringClass().getDeclaredMethod("home",ServerPlayer.class);
        config.setAccessible(true);view.setAccessible(true);home.setAccessible(true);
        var inv=new Inventory(player);
        when(player.getInventory()).thenReturn(inv);when(player.getUUID()).thenReturn(buyer);
        doAnswer(call->{player.containerMenu=call.<MenuProvider>getArgument(0).createMenu(1,inv,player);
            return OptionalInt.of(1);}).when(player).openMenu(any(MenuProvider.class));
        try(var permissions=mockStatic(PermissionAPI.class);var commands=mockStatic(ShopCommands.class)) {
            permissions.when(()->PermissionAPI.hasPermission(buyer,"bigbangessentials.gems.balance")).thenReturn(true);
            commands.when(()->ShopCommands.authentication(player)).thenReturn("official");
            commands.when(()->ShopCommands.execute(player,"menu",SKU)).thenAnswer(i->
                ShopService.command(audience,new String[]{"menu",SKU})?1:0);
            home.invoke(view.newInstance(null,config.invoke(null),new GemBalanceView(buyer,0,0,0),Set.of(),List.of(),null),player);
            player.containerMenu.clicked(24,0,ClickType.PICKUP,player);
            assertTrue(player.containerMenu.getSlot(20).getItem().getHoverName().getString().contains("9,90"));
            player.containerMenu.clicked(20,0,ClickType.PICKUP,player);
            commands.verify(()->ShopCommands.execute(player,"menu",SKU));
        }
        var email=ShopService.chatEmail(buyer,"fixture@example.invalid");
        assertNotNull(email);email.run();
        assertNotNull(confirm);
        Thread.sleep(800);
        ShopService.command(audience,confirm);
        assertEquals(1,creations.get());assertEquals(1,maps.get());
    }

    private static void sql(DatabaseManager db,String query) {
        db.getExecutor().transaction(c->{try(var s=c.createStatement()){s.execute(query);}return true;}).join();
    }

    @Test void paidShopReceiptSurvivesBothFailureWindows() throws Exception {
        SharedConstants.tryDetectVersion(); Bootstrap.bootStrap();
        Path config=Path.of(System.getenv("PIX_LAB_CONFIG"));
        assertTrue(config.getParent().getFileName().toString().startsWith("gem-pix-lab-"));
        var mysql=JsonParser.parseString(Files.readString(config)).getAsJsonObject().getAsJsonObject("mysql");
        assertEquals("127.0.0.1",mysql.get("host").getAsString());
        assertTrue(mysql.get("database").getAsString().matches("pix_lab_[a-f0-9]{12}"));
        assertEquals("pixlab",mysql.get("username").getAsString());
        int port=mysql.get("port").getAsInt();assertTrue(port>1024&&port!=3306);
        var saved=(Properties)System.getProperties().clone();
        var db=DatabaseManager.getInstance();
        var cfg=new GemConfig();
        var packages=temp.resolve("packages.properties");
        Files.writeString(packages,"enabled=true\napproved=true\np1=50,990\np2=110,1990\np3=240,3990\np4=520,7990\np5=1100,14990");
        try(var files=mockStatic(ResourceUtil.class);var managers=mockStatic(GemsManager.class);
            var api=mockStatic(WebStoreFulfillmentService.class);
            var dispatcher=mockStatic(GemOrders.class,CALLS_REAL_METHODS)) {
            // Keep thread-local test doubles on the test thread. Production uses a dedicated executor.
            dispatcher.when(()->GemOrders.submit(anyString(),any(JsonObject.class))).thenAnswer(call->{
                GemOrders.submit(call.getArgument(0),call.getArgument(1),Runnable::run);return null;
            });
            files.when(()->ResourceUtil.getConfigFile("database.json")).thenReturn(config.toFile());
            files.when(()->ResourceUtil.getConfigPath("gem-shop/packages.properties")).thenReturn(packages);
            files.when(()->ResourceUtil.getConfigPath("gem-shop/safari.properties")).thenReturn(packages);
            var manager=mock(GemsManager.class);managers.when(GemsManager::getInstance).thenReturn(manager);
            when(manager.getConfig()).thenReturn(cfg);when(manager.isGemsEnabled()).thenReturn(true);
            db.initialize();assertTrue(db.isReady());assertEquals(DatabaseType.MYSQL,db.getType());
            var wallet=new DatabaseGemsService(db,cfg);
            String url="jdbc:mysql://127.0.0.1:"+port+"/"+mysql.get("database").getAsString()+"?useSSL=false";
            String password=mysql.get("password").getAsString();
            SqlDatabaseManager.initialize(url,"pixlab",password);
            EasyVipConfig.webstore.shopEnabled=true; EasyVipConfig.fulfillment.serverId="bigmoncraft";
            for(String key:List.of("50_990","110_1990","240_3990","520_7990","1100_14990")) {
                var p=new FulfillmentProductConfig();p.sku="bmc_gems_v1_"+key;p.shopEnabled=true;p.type="gems";
                EasyVipConfig.fulfillment.products.put(p.sku,p);
            }
            var worker=mock(ScheduledExecutorService.class);
            doAnswer(i->{i.<Runnable>getArgument(0).run();return null;}).when(worker).execute(any(Runnable.class));
            var field=ShopService.class.getDeclaredField("worker");field.setAccessible(true);field.set(null,worker);
            ShopService.privateCommandLogging=true;
            api.when(()->WebStoreFulfillmentService.shopRequest(anyString(),any())).thenAnswer(i->shop(i.getArgument(0),i.getArgument(1)));
            System.setProperty("bigbangessentials.gems.shop","true");
            assertFalse(GemOrders.available());
            System.setProperty("bigbangessentials.gems.easyvip","true");
            assertTrue(GemOrders.available());
            var audience=new ShopService.Audience(){
                public UUID uuid(){return buyer;}
                public String name(){return "Synthetic";}
                public String authMethod(){return "official";}
                public void activate(String c){fail("manual key");}
                public void send(String text,String action,String value){assertFalse(text.contains("fixture@example.invalid"));}
                public void map(String id,byte[] colors,long until,String info){assertEquals(order,id);maps.incrementAndGet();}
                public boolean showMenu(String title,List<ShopService.MenuButton> buttons){
                    confirm=buttons.stream().filter(b->b.slot()==14).findFirst().orElseThrow().arguments();return true;
                }
            };
            menu(mock(ServerPlayer.class),audience);
            var poll=ShopService.class.getDeclaredMethod("poll");poll.setAccessible(true);poll.invoke(null);
            assertEquals(0,wallet.getBalance(buyer).totalBalance());
            var marker=GemOrders.marker(EasyVipConfig.fulfillment.products.get(SKU),buyer,1);
            marker.setCode("TEST-"+line);
            SqlDatabaseManager.withConnection(c->{
                SqlDatabaseManager.insertKeyRecord(c,marker);
                ShopLedger.register(c,line,marker.getCode(),buyer.toString(),"BBS-1");return null;
            });
            var item=new JsonObject();item.addProperty("line_item_id",line);item.addProperty("sku",SKU);
            item.addProperty("status","ready");item.addProperty("code_ready",false);
            purchase.getAsJsonArray("items").add(item);purchase.addProperty("status","delivery_pending");
            purchase.addProperty("email_sent",true);purchase.addProperty("pix_ready",false);
            sql(db,"CREATE TRIGGER gem_failure BEFORE UPDATE ON bbe_gem_accounts FOR EACH ROW SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='rollback'");
            poll.invoke(null);
            assertEquals(0,wallet.getBalance(buyer).totalBalance());assertTrue(wallet.getHistory(buyer,1,20).isEmpty());
            sql(db,"DROP TRIGGER gem_failure");
            sql(db,"CREATE TRIGGER receipt_failure BEFORE UPDATE ON easyvip_gem_receipts FOR EACH ROW SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='rollback'");
            poll.invoke(null);assertEquals(50,wallet.getBalance(buyer).totalBalance());
            assertEquals("gem_crediting",ShopLedger.state(buyer,"BBS-1"));
            var receipt=wallet.getHistory(buyer,1,20).getFirst().transactionId();
            sql(db,"DROP TRIGGER receipt_failure");
            db.shutdown();SqlDatabaseManager.shutdown();db.initialize();SqlDatabaseManager.initialize(url,"pixlab",password);
            poll.invoke(null);poll.invoke(null);
            var fresh=new DatabaseGemsService(db,cfg);
            assertEquals("gem_credited",ShopLedger.state(buyer,"BBS-1"));
            assertEquals(receipt.toString(),GemOrders.receipt(line));
            assertTrue(ShopLedger.syncPayload().getAsJsonArray("receipts").isEmpty());
            SqlDatabaseManager.withConnection(c->{ GemOrders.confirm(c,line);return null; });
            item.addProperty("status","used");purchase.addProperty("status","delivered");
            poll.invoke(null);
            assertEquals("used",ShopLedger.state(buyer,"BBS-1"));
            assertEquals(50,fresh.getBalance(buyer).totalBalance());
            assertEquals(1,fresh.getHistory(buyer,1,20).size());
            assertEquals(receipt,fresh.getHistory(buyer,1,20).getFirst().transactionId());
            assertNull(ShopLedger.code(buyer,"BBS-1"));
            assertTrue(ShopLedger.requests(null,20).isEmpty());
            cfg.balances.maxBalance=50;
            assertThrows(IllegalArgumentException.class,()->GemOrders.credit(buyer,SKU,UUID.randomUUID().toString(),UUID.randomUUID().toString()));
            assertEquals(50,fresh.getBalance(buyer).totalBalance());
            System.out.println("PASS cash > EasyVIP menu > Pix map > rollback > interrupted receipt > reconnect > 50 gems once");
        } finally { ShopService.stop(); SqlDatabaseManager.shutdown();db.shutdown();System.setProperties(saved); }
    }
}
