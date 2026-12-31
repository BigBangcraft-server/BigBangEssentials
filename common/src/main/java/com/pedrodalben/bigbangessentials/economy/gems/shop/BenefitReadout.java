package com.pedrodalben.bigbangessentials.economy.gems.shop;

import java.util.List;
import java.util.UUID;

/** Read only the same entitlement provider and live Safari clock used by gameplay. */
public final class BenefitReadout {
    private BenefitReadout() {}
    public record Hat(String id, String label) {}
    private static String title(String skill) {
        return switch (skill) {
            case "acrobatics" -> "Acrobacia";
            case "alchemy" -> "Alquimia";
            case "archery" -> "Arco";
            case "axes" -> "Machados";
            case "crossbows" -> "Bestas";
            case "excavation" -> "Escavação";
            case "fishing" -> "Pesca";
            case "herbalism" -> "Herbalismo";
            case "maces" -> "Maças";
            case "mining" -> "Mineração";
            case "repair" -> "Reparo";
            case "salvage" -> "Salvamento";
            case "smelting" -> "Fundição";
            case "spears" -> "Lanças";
            case "swords" -> "Espadas";
            case "taming" -> "Domesticação";
            case "tridents" -> "Tridentes";
            case "unarmed" -> "Desarmado";
            case "woodcutting" -> "Corte de madeira";
            case "hunter" -> "Caçador";
            case "breeder" -> "Criador";
            case "trainer" -> "Treinador";
            case "researcher" -> "Pesquisador";
            default -> skill;
        };
    }
    public static Hat hat(UUID player) {
        String id = HeadSkillXp.currentSelection(player);
        if (id == null) return new Hat("", "");
        String skill = HeadSkillXp.SKILLS.get(id);
        if (skill == null) return new Hat("", "");
        int xp = HeadSkillXp.percent(player, skill);
        int practice = HeadSkillXp.practicePercent(player, skill);
        if (xp <= 0 && practice <= 0) return new Hat(id, "");
        return new Hat(id, title(skill) + " • +" + Math.max(xp, practice) + (practice > 0 ? "% de prática local" : "% de XP elegível"));
    }

    // Prices and checkout are irrelevant here. Never read shop files on a server tick.
    private static final StoreOffers.Config DISPLAY = new StoreOffers.Config(false,0,0,0,false,List.of());
    public static List<List<String>> timers(UUID player) {
        return StoreOffers.offers(player, DISPLAY).stream().filter(b -> !b.combo() && b.minutes() > 0)
                .map(StoreOffers.Boost::row).limit(12).toList();
    }
}
