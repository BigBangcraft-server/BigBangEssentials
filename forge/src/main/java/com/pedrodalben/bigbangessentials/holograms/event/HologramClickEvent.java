package com.pedrodalben.bigbangessentials.holograms.event;

import com.pedrodalben.bigbangessentials.holograms.api.HologramActionTrigger;
import com.pedrodalben.bigbangessentials.holograms.api.HologramDefinition;
import net.minecraft.server.level.ServerPlayer;

public final class HologramClickEvent extends HologramEvent {
    private final ServerPlayer player;
    private final HologramActionTrigger clickType;
    private final int pageIndex;
    private final int lineIndex;

    public HologramClickEvent(HologramDefinition definition, ServerPlayer player,
                               HologramActionTrigger clickType, int pageIndex) {
        this(definition, player, clickType, pageIndex, -1);
    }

    public HologramClickEvent(HologramDefinition definition, ServerPlayer player, HologramActionTrigger clickType,
                              int pageIndex, int lineIndex) {
        super(definition);
        this.lineIndex = lineIndex;
        this.player = player;
        this.clickType = clickType;
        this.pageIndex = pageIndex;
    }

    public ServerPlayer getPlayer() {
        return player;
    }

    public HologramActionTrigger getClickType() {
        return clickType;
    }

    public int getLineIndex() { return lineIndex; }

    public int getPageIndex() {
        return pageIndex;
    }
}
