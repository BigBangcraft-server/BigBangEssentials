package com.pedrodalben.bigbangessentials.holograms.action;

import com.pedrodalben.bigbangessentials.holograms.api.BigBangHolograms;
import com.pedrodalben.bigbangessentials.holograms.api.HologramAction;
import com.pedrodalben.bigbangessentials.holograms.api.HologramActionTrigger;
import com.pedrodalben.bigbangessentials.holograms.api.HologramDefinition;
import com.pedrodalben.bigbangessentials.holograms.api.HologramPage;
import net.minecraft.server.level.ServerPlayer;

import java.util.Optional;

public final class InteractionHandler {

    private final ActionEngine actionEngine;
    private int cooldownTicks = 10;

    public InteractionHandler(ActionEngine actionEngine) {
        this.actionEngine = actionEngine;
    }

    public void setCooldownTicks(int cooldownTicks) {
        this.cooldownTicks = Math.max(0, cooldownTicks);
    }

    public boolean handleClick(ServerPlayer player, int entityId, HologramActionTrigger trigger) {
        var session = com.pedrodalben.bigbangessentials.holograms.service.BigBangHologramsManager
            .getInstance().getViewerService().getSession(player);
        String id = session.entityIdToHologram().get(entityId);
        if (id == null || !session.visibleIds().contains(id)) return false;
        var rendered = session.fingerprints().get(id);
        if (rendered == null) return false;
        Optional<HologramDefinition> optDef = BigBangHolograms.getApi().findDefinition(id);
        if (optDef.isEmpty()) {
            return false;
        }

        HologramDefinition definition = optDef.get();

        if (definition.flags().contains(com.pedrodalben.bigbangessentials.holograms.api.HologramFlag.DISABLE_ACTIONS)) {
            return false;
        }

        HologramPage page = getPage(definition, rendered.pageIndex());
        if (page == null || page.flags().contains(com.pedrodalben.bigbangessentials.holograms.api.HologramFlag.DISABLE_ACTIONS)
            || !com.pedrodalben.bigbangessentials.holograms.render.RenderService.permitted(player, definition.requiredPermission())
            || !com.pedrodalben.bigbangessentials.holograms.render.RenderService.permitted(player, page.requiredPermission())
            || !session.acceptClick(entityId, player.level().getGameTime(), cooldownTicks)) {
            return false;
        }

        for (HologramAction action : page.actions()) {
            if (action.trigger() == trigger) {
                actionEngine.execute(action, player, definition);
            }
        }

        return true;
    }

    private static HologramPage getPage(HologramDefinition definition, int pageIndex) {
        if (pageIndex < 0 || pageIndex >= definition.pages().size()) {
            return null;
        }
        return definition.pages().get(pageIndex);
    }
}
