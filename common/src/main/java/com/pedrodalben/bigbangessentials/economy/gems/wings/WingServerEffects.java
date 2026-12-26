package com.pedrodalben.bigbangessentials.economy.gems.wings;

import com.pedrodalben.bigbangessentials.teleportation.CombatTracker;
import java.lang.reflect.Method;
import java.util.Optional;
import java.util.Set;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;

import static com.pedrodalben.bigbangessentials.economy.gems.wings.WingBenefits.*;

/** Server adapter for the explicitly enabled Fabric effects. */
final class WingServerEffects {
    private static final ResourceLocation ID = ResourceLocation.fromNamespaceAndPath("bigbangessentials", "wing");
    private final Method candidate;
    private final Set<String> allowed;

    WingServerEffects() throws ReflectiveOperationException {
        this(Class.forName("com.pedrodalben.bigminecraftaddons.wings.WingServer")
                .getMethod("benefitCandidateV1", ServerPlayer.class));
    }

    static WingServerEffects multiplayer(String filter) throws ReflectiveOperationException {
        return new WingServerEffects(Class.forName("com.pedrodalben.bigminecraftaddons.wings.WingServer")
                .getMethod("benefitCandidateV1", ServerPlayer.class), filter);
    }

    WingServerEffects(Method method) {
        this(method, System.getProperty("bigbangessentials.wings.trialWings"));
    }

    WingServerEffects(Method method, String filter) {
        candidate = method;
        // An omitted filter preserves existing opt-in labs. Empty means no effects.
        allowed = filter == null ? null : filter.isEmpty() ? Set.of() : Set.of(filter.split(",", -1));
        if (allowed != null && allowed.stream().anyMatch(id -> !id.matches("wing_(0[1-9]|1[0-5])")))
            throw new IllegalArgumentException("Invalid wing ID list");
    }

    String selected(ServerPlayer player) throws ReflectiveOperationException {
        String id = (String) candidate.invoke(null, player);
        return id != null && (allowed == null || allowed.contains(id)) ? id : "";
    }

    // Caller supplies a fresh receipt snapshot from GemsApi.wingsAsync, current vetoes and event cursor.
    // Never retain Session across a tick. Recheck live selection before applying a result.
    Optional<Decision> evaluate(ServerPlayer player, WingBenefits policy, Session session,
                                        Effect effect, Cursor cursor, long now, long sequence) {
        try {
            if (!player.server.isSameThread() || !player.getUUID().equals(session.player())
                    || CombatTracker.isInCombat(player) || !session.wing().equals(selected(player)))
                return Optional.empty();
            return policy.simulate(session, effect, cursor, now, sequence, null);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError unavailable) {
            return Optional.empty();
        }
    }

    record Amount(float value, Cursor next) {}

    // Only replace the amount at the FoodData natural heal call, never schedule a potion or a timer.
    Amount naturalHeal(ServerPlayer player, WingBenefits policy, Session session, Cursor cursor,
                       long now, long sequence, float base) {
        if (!player.server.isSameThread()) throw new IllegalStateException("server thread required");
        if (session == null || !Float.isFinite(base) || base <= 0 || !player.isAlive()
                || !player.isHurt() || player.isSprinting() || !player.onGround()
                || player.getFoodData().getFoodLevel() < 18
                || !player.level().getGameRules().getBoolean(net.minecraft.world.level.GameRules.RULE_NATURAL_REGENERATION))
            return new Amount(base, cursor);
        return evaluate(player, policy, session, Effect.REST_REGEN, cursor, now, sequence)
                .map(d -> new Amount((float) Math.min(player.getMaxHealth() - player.getHealth(),
                        d.adjusted(base)), d.next())).orElseGet(() -> new Amount(base, cursor));
    }

    // Call only for unassisted falls before damage. Never touch a PvP knockback or attack.
    Amount fallDamage(ServerPlayer player, WingBenefits policy, Session session, Cursor cursor,
                      long now, long sequence, float base, boolean accidental) {
        if (session == null || !accidental || !Float.isFinite(base) || base <= 0) return new Amount(base, cursor);
        return evaluate(player, policy, session, Effect.FEATHER_FALL, cursor, now, sequence)
                .map(d -> new Amount((float) d.adjusted(base), d.next())).orElseGet(() -> new Amount(base, cursor));
    }

    // Call on the server thread before movement and on changes. Return the cursor for durable storage.
    Cursor attributes(ServerPlayer player, WingBenefits policy, Session session, Cursor cursor, long now, long sequence) {
        if (!player.server.isSameThread()) throw new IllegalStateException("server thread required");
        var walk = player.getAttribute(Attributes.MOVEMENT_SPEED);
        var mine = player.getAttribute(Attributes.BLOCK_BREAK_SPEED);
        var decision = Optional.<Decision>empty();
        if (session != null && player.onGround() && !player.isSprinting() && !player.isFallFlying()) {
            decision = evaluate(player, policy, session, Effect.WALK_SPEED, cursor, now, sequence);
            if (decision.isEmpty() && player.getMainHandItem().is(net.minecraft.tags.ItemTags.PICKAXES))
                decision = evaluate(player, policy, session, Effect.MINING_SPEED, cursor, now, sequence);
        }
        apply(walk, decision, Effect.WALK_SPEED);
        apply(mine, decision, Effect.MINING_SPEED);
        return decision.map(Decision::next).orElse(cursor);
    }

    static void clear(ServerPlayer player) {
        if (!player.server.isSameThread()) throw new IllegalStateException("server thread required");
        apply(player.getAttribute(Attributes.MOVEMENT_SPEED), Optional.empty(), Effect.WALK_SPEED);
        apply(player.getAttribute(Attributes.BLOCK_BREAK_SPEED), Optional.empty(), Effect.MINING_SPEED);
    }

    static void apply(AttributeInstance attribute, Optional<Decision> decision, Effect target) {
        if (attribute == null) return;
        var current = attribute.getModifier(ID);
        var selected = decision.filter(d -> d.rule().effect() == target)
                .filter(d -> attribute.getModifiers().stream().allMatch(m -> m.id().equals(ID)));
        if (selected.isEmpty()) {
            if (current != null) attribute.removeModifier(ID);
            return;
        }
        var modifier = new AttributeModifier(ID, selected.get().rule().value() / 100.0,
                AttributeModifier.Operation.ADD_MULTIPLIED_BASE);
        if (!modifier.equals(current)) attribute.addOrUpdateTransientModifier(modifier);
    }
}
