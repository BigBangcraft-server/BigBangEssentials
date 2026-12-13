package com.pedrodalben.bigbangessentials.tablist.integration;

import com.pedrodalben.bigbangessentials.tablist.TablistModule;
import com.pedrodalben.bigbangessentials.tablist.api.TablistInvalidationReason;
import java.util.UUID;

public class NickTabIntegration {
    public static void onNickChange(UUID playerId, String newNick) {
        var tablist = TablistModule.getInstance();
        if (tablist == null) return;
        var coordinator = tablist.getCoordinator();
        if (coordinator == null) return;
        var state = coordinator.getPlayerState(playerId);
        if (state != null) {
            state.setNick(newNick);
        }
        tablist.invalidatePlayer(playerId, TablistInvalidationReason.NICK_CHANGED);
    }
}
