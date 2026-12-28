package com.pedrodalben.bigbangessentials.economy.gems.shop;

import com.pedrodalben.bigbangessentials.database.DatabaseManager;
import com.pedrodalben.bigbangessentials.database.DatabaseType;
import com.pedrodalben.bigbangessentials.economy.gems.api.*;
import com.pedrodalben.bigbangessentials.economy.gems.manager.GemsManager;
import com.pedrodalben.bigbangessentials.economy.gems.service.DatabaseGemsService;
import java.util.*;

/** Typed server integration. No checkout, token, console command or client balance input. */
public final class EasyVipWallet {
    private EasyVipWallet() {}
    private record Pack(int amount,int cents) {}
    // Keep previous SKU versions for outstanding receipts when publishing a new table.
    private static final Map<String,Pack> PACKS=Map.of(
        "bmc_gems_v1_50_990",new Pack(50,990),
        "bmc_gems_v1_110_1990",new Pack(110,1990),
        "bmc_gems_v1_240_3990",new Pack(240,3990),
        "bmc_gems_v1_520_7990",new Pack(520,7990),
        "bmc_gems_v1_1100_14990",new Pack(1100,14990));

    static boolean enabled() {
        return Boolean.getBoolean("bigbangessentials.gems.easyvip")
            && !Boolean.getBoolean("bigbangessentials.gems.pixSandbox");
    }

    private static boolean ready() {
        var db=DatabaseManager.getInstance();
        return enabled() && db.isReady() && db.getType()==DatabaseType.MYSQL
            && GemsManager.getInstance().isGemsEnabled();
    }

    public static boolean available(String sku) {
        var pack=PACKS.get(sku);
        if (pack==null || !ready() || !GemsApi.salesEnabled()) return false;
        var table=StoreOffers.load();
        return table.checkout() && table.packs().stream().anyMatch(p->p.gems()==pack.amount && p.cents()==pack.cents);
    }

    /** Called by EasyVIP after signed status, local SQL request and paid delivery have matched. */
    public static UUID credit(UUID buyer,String sku,String order,String line) {
        if (!ready()) throw new IllegalStateException("easyvip_wallet_unavailable");
        return apply(new DatabaseGemsService(DatabaseManager.getInstance(),GemsManager.getInstance().getConfig()),
                buyer,sku,order,line);
    }

    static UUID apply(DatabaseGemsService wallet,UUID buyer,String sku,String order,String line) {
        var pack=PACKS.get(sku);
        if (buyer==null || pack==null || !UUID.fromString(order).toString().equals(order)
                || !UUID.fromString(line).toString().equals(line)) throw new IllegalArgumentException("invalid_paid_order");
        var result=wallet.credit(new GemCreditRequest(buyer,pack.amount,"easyvip","gem_pack",null,
                "easyvip:gems:"+order,order,Map.of("sku",sku,"line",line,"currency","BRL",
                "cents",Integer.toString(pack.cents),"server","bigmoncraft")));
        if (!result.success() && result.failure()!=null) {
            switch(result.failure()) {
                case PERSISTENCE_FAILURE, SHUTTING_DOWN, DISABLED, UNKNOWN -> throw new IllegalStateException("gem_receipt_pending");
                default -> throw new IllegalArgumentException("gem_receipt_review_"+result.failure().name());
            }
        }
        if (!result.success() || result.transactionId()==null) throw new IllegalStateException("gem_receipt_pending");
        return result.transactionId();
    }
}
