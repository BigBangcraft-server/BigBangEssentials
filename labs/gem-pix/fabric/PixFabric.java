package com.pedrodalben.bigbangessentials.economy.gems.pix;

import com.pedrodalben.bigbangessentials.economy.gems.manager.GemsManager;
import com.pedrodalben.bigbangessentials.economy.gems.api.GemsApi;
import com.pedrodalben.bigbangessentials.util.ResourceUtil;
import java.nio.file.*;
import java.nio.charset.StandardCharsets;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.*;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.event.Event;
import net.minecraft.resources.ResourceLocation;
import org.slf4j.LoggerFactory;

public final class PixFabric implements ModInitializer {
    private GemPixLab lab;

    @Override public void onInitialize() {
        if (!Boolean.getBoolean("bigbangessentials.gems.pixSandbox")) return;
        ServerLifecycleEvents.SERVER_STARTED.register(server->{
            if (!GemsApi.salesEnabled() || GemsApi.externalSalesEnabled() || !server.usesAuthentication()) return;
            try (var packages=Files.newBufferedReader(ResourceUtil.getConfigPath("gem-shop/packages.properties"))) {
                lab=GemPixLab.start(Path.of(System.getenv("PIX_LAB_DIR")),GemsManager.getInstance().getConfig(),packages,
                    System.getenv("MERCADO_PAGO_SANDBOX_ACCESS_TOKEN"),System.getenv("MERCADO_PAGO_SANDBOX_COLLECTOR_ID"),
                    System.getenv("MERCADO_PAGO_SANDBOX_WEBHOOK_SECRET").getBytes(StandardCharsets.UTF_8));
                lab.listen(Integer.parseInt(System.getenv("PIX_LAB_WEBHOOK_PORT")));
            } catch(Exception failure) {
                stop();
                LoggerFactory.getLogger(PixFabric.class).warn("Pix sandbox desativado. Confira o ambiente isolado.");
            }
        });
        ServerTickEvents.END_SERVER_TICK.register(server->{ if(lab!=null) lab.tick(); });
        ServerPlayConnectionEvents.DISCONNECT.register((handler,server)->{ if(lab!=null) lab.logout(handler.player); });
        var phase=ResourceLocation.fromNamespaceAndPath("bigbangessentials","stop_pix");
        ServerLifecycleEvents.SERVER_STOPPING.addPhaseOrdering(phase,Event.DEFAULT_PHASE);
        ServerLifecycleEvents.SERVER_STOPPING.register(phase,server->stop());
    }

    private void stop() {
        if(lab==null) return;
        try { lab.close(); }
        catch(Exception failure) { LoggerFactory.getLogger(PixFabric.class).warn("Pix sandbox em encerramento. Revisar pedidos."); }
        finally { lab=null; }
    }
}
