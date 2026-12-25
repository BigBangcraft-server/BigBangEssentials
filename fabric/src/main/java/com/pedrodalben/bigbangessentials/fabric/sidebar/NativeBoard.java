package com.pedrodalben.bigbangessentials.fabric.sidebar;

import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.numbers.BlankFormat;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientboundResetScorePacket;
import net.minecraft.network.protocol.game.ClientboundSetDisplayObjectivePacket;
import net.minecraft.network.protocol.game.ClientboundSetObjectivePacket;
import net.minecraft.network.protocol.game.ClientboundSetScorePacket;
import net.minecraft.world.scores.DisplaySlot;
import net.minecraft.world.scores.Objective;
import net.minecraft.world.scores.Scoreboard;
import net.minecraft.world.scores.criteria.ObjectiveCriteria;

/** A private packet stream. Never register objectives in the shared server scoreboard. */
final class NativeBoard {
    static final String OWNER = "bbe_hud_owner";
    static final String NAME = "bbe_porto";
    private boolean owned;
    private boolean tracksPins;

    void tracking(boolean active, Consumer<Packet<?>> send) {
        if (tracksPins == active) return;
        send.accept(new ClientboundSetObjectivePacket(objective("bbe_pins", ""), active ? 0 : 1));
        tracksPins = active;
    }
    private String title;
    private List<String> rows = List.of();

    private static Component text(String raw) {
        var out = Component.empty();
        Style style = Style.EMPTY;
        int start = 0;
        for (int i = 0; i < raw.length() - 1; i++) {
            if (raw.charAt(i) != '&') continue;
            var code = ChatFormatting.getByCode(raw.charAt(i + 1));
            if (code == null) continue;
            out.append(Component.literal(raw.substring(start, i)).setStyle(style));
            style = style.applyLegacyFormat(code);
            start = i + 2;
            i++;
        }
        return out.append(Component.literal(raw.substring(start)).setStyle(style));
    }

    private static Objective objective(String name, String label) {
        return new Objective(new Scoreboard(), name, ObjectiveCriteria.DUMMY, text(label),
                ObjectiveCriteria.RenderType.INTEGER, false, BlankFormat.INSTANCE);
    }

    void update(boolean manage, String nextTitle, List<String> next, Consumer<Packet<?>> send) {
        if (manage && !owned) {
            send.accept(new ClientboundSetObjectivePacket(objective(OWNER, ""), 0));
            owned = true;
        }
        if (!manage || next.isEmpty()) {
            tracking(false, send);
            // Removing our own objective detaches it without ever clearing a foreign display slot.
            if (title != null) send.accept(new ClientboundSetObjectivePacket(objective(NAME, ""), 1));
            title = null;
            rows = List.of();
            if (!manage && owned) {
                send.accept(new ClientboundSetObjectivePacket(objective(OWNER, ""), 1));
                owned = false;
            }
            return;
        }
        boolean create = title == null;
        if (!nextTitle.equals(title))
            send.accept(new ClientboundSetObjectivePacket(objective(NAME, nextTitle), create ? 0 : 2));
        for (int i = 0; i < next.size(); i++) {
            if (i < rows.size() && rows.get(i).equals(next.get(i))) continue;
            send.accept(new ClientboundSetScorePacket("$bbe.row." + i, NAME, 15 - i,
                    Optional.of(text(next.get(i))), Optional.of(BlankFormat.INSTANCE)));
        }
        for (int i = next.size(); i < rows.size(); i++)
            send.accept(new ClientboundResetScorePacket("$bbe.row." + i, NAME));
        if (create) send.accept(new ClientboundSetDisplayObjectivePacket(DisplaySlot.SIDEBAR, objective(NAME, nextTitle)));
        title = nextTitle;
        rows = List.copyOf(next);
    }
}
