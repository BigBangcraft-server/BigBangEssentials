package com.pedrodalben.bigbangessentials.holograms.action;

import com.pedrodalben.bigbangessentials.holograms.api.*;
import com.pedrodalben.bigbangessentials.holograms.event.*;
import com.pedrodalben.bigbangessentials.holograms.render.RenderService;
import com.pedrodalben.bigbangessentials.holograms.service.BigBangHologramsManager;
import net.minecraft.network.protocol.game.ServerboundInteractPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.phys.Vec3;

public final class InteractionHandler {
    private final ActionEngine actionEngine;
    private int cooldownTicks = 10;

    public InteractionHandler(ActionEngine actionEngine) { this.actionEngine = actionEngine; }

    public void setCooldownTicks(int ticks) { cooldownTicks = Math.max(0, ticks); }

    public static boolean route(ServerPlayer player, int entityId, ServerboundInteractPacket packet) {
        if (entityId < 1_500_000_000) return false;
        var manager = BigBangHologramsManager.getInstance();
        var session = manager.getViewerService().existing(player.getUUID());
        if (session == null || !session.targets().containsKey(entityId)) return false;
        var server = player.getServer();
        if (server == null) return true;
        server.execute(() -> {
            if (server.getPlayerList().getPlayer(player.getUUID()) != player) return;
            packet.dispatch(new ServerboundInteractPacket.Handler() {
                private void click(boolean left) {
                    boolean shift = packet.isUsingSecondaryAction();
                    var trigger = left
                        ? (shift ? HologramActionTrigger.SHIFT_LEFT_CLICK : HologramActionTrigger.LEFT_CLICK)
                        : (shift ? HologramActionTrigger.SHIFT_RIGHT_CLICK : HologramActionTrigger.RIGHT_CLICK);
                    manager.getInteractionHandler().handleClick(player, entityId, trigger);
                }
                public void onAttack() { click(true); }
                public void onInteraction(InteractionHand hand) { if (hand == InteractionHand.MAIN_HAND) click(false); }
                public void onInteraction(InteractionHand hand, Vec3 point) { onInteraction(hand); }
            });
        });
        return true;
    }

    public boolean handleClick(ServerPlayer player, int entityId, HologramActionTrigger trigger) {
        var manager = BigBangHologramsManager.getInstance();
        var session = manager.getViewerService().existing(player.getUUID());
        if (session == null || player.isSpectator() || !player.isAlive()) return false;
        var target = session.targets().get(entityId);
        String id = session.entityIdToHologram().get(entityId);
        if (target == null || id == null || !session.visibleIds().contains(id)) return false;
        var hologram = manager.getRegistry().get(id);
        if (hologram == null) return false;
        var def = hologram.definition();
        if (!def.enabled() || !def.location().dimension().equals(player.level().dimension())
            || player.distanceToSqr(target.x(), target.y(), target.z()) > 36
            || !RenderService.permitted(player, def.requiredPermission())
            || manager.getRenderService().effectivePage(hologram, player) != target.page()) return false;
        var page = def.pages().get(target.page());
        var line = target.source();
        if (target.line() >= page.lines().size() || page.lines().get(target.line()) != line
            || !RenderService.visibleLine(player, line) || def.flags().contains(HologramFlag.DISABLE_ACTIONS)
            || page.flags().contains(HologramFlag.DISABLE_ACTIONS) || line.flags().contains(HologramFlag.DISABLE_ACTIONS)) return false;
        var actions = java.util.stream.Stream.concat(page.actions().stream(), line.extras().actions().stream())
            .filter(action -> action.trigger() == trigger).toList();
        if (actions.isEmpty() || !session.acceptClick(hologram.entityId(), player.level().getGameTime(), cooldownTicks)) return false;
        var event = new HologramClickEvent(def, player, trigger, target.page(), target.line());
        HologramEventBus.get().post(event);
        if (!event.isCancelled()) for (var action : actions) actionEngine.execute(action, player, def);
        return true;
    }
}
