package com.pedrodalben.bigbangessentials.economy.gems.wings;

import java.util.IdentityHashMap;
import java.util.Map;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ai.attributes.*;
import net.minecraft.world.entity.projectile.FishingHook;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.phys.Vec3;
import static com.pedrodalben.bigbangessentials.economy.gems.wings.WingBenefits.Effect.*;

/** Fabric event endpoints. Only the server can issue an action. */
public final class WingActions {
    private static final ResourceLocation SWIM = ResourceLocation.fromNamespaceAndPath("bigbangessentials", "wing_swim");
    private static final Map<Block, Item> CROPS = Map.of(Blocks.WHEAT, Items.WHEAT, Blocks.CARROTS, Items.CARROT,
            Blocks.POTATOES, Items.POTATO, Blocks.BEETROOTS, Items.BEETROOT);
    private final IdentityHashMap<ItemStack,Integer> timers = new IdentityHashMap<>();
    private Vec3 last;

    void reset() {
        last = null;
        timers.clear();
    }

    static void register() {
        PlayerBlockBreakEvents.AFTER.register((world, actor, pos, state, blockEntity) -> {
            if (!(actor instanceof ServerPlayer p) || p.level() != world || !p.canInteractWithBlock(pos, 1)
                    || !(state.getBlock() instanceof CropBlock crop) || !crop.isMaxAge(state)
                    || !world.getGameRules().getBoolean(net.minecraft.world.level.GameRules.RULE_DOBLOCKDROPS)
                    || p.getMainHandItem().isEnchanted()) return;
            Item produce = CROPS.get(crop);
            if (produce != null && WingTrial.roll(p, HARVEST)) p.getInventory().add(new ItemStack(produce));
        });
    }

    public static int fishing(FishingHook hook, int ticks) {
        // PortHook also uses the vanilla wire type but belongs to ranked fishing.
        if (ticks <= 0 || hook.getClass() != FishingHook.class || hook.getType() != net.minecraft.world.entity.EntityType.FISHING_BOBBER
                || !(hook.getPlayerOwner() instanceof ServerPlayer p) || p.fishing != hook
                || p.distanceToSqr(hook) > 256 || p.level() != hook.level()) return ticks;
        return (int)Math.ceil(WingTrial.scalar(p, FISH_WAIT_SAVING, ticks));
    }

    public static boolean saveRocket(ServerPlayer p, ItemStack stack) {
        var fireworks = stack.get(DataComponents.FIREWORKS);
        return p.isFallFlying() && !p.hasInfiniteMaterials() && stack.is(Items.FIREWORK_ROCKET)
                && fireworks != null && fireworks.explosions().isEmpty() && fireworks.flightDuration() == 1
                && WingTrial.roll(p, ROCKET_SAVING);
    }

    public static float fall(ServerPlayer p, float amount) {
        if (p.getLastHurtByMob() != null || p.isFallFlying() || p.isPassenger() || p.getItemBySlot(
                net.minecraft.world.entity.EquipmentSlot.FEET).isEnchanted()) return amount;
        return (float)WingTrial.scalar(p, FEATHER_FALL, amount);
    }

    // Vanilla 1.21.1 forward terminal speed = (.02 + (speed-.02)*k) / (.1 + .354*k).
    // Invert the water travel equation, taking the midwater efficiency halving into account.
    static double efficiency(double speed, double scale, boolean grounded) {
        if (!(speed >= .129 && speed <= .131 && scale > 1 && scale <= 1.10)) return 0;
        double k = .02 * (scale - 1) / (speed - .02 - .0708 * scale);
        return (grounded ? 1 : 2) * k;
    }

    static void clear(ServerPlayer p) {
        var water = p.getAttribute(Attributes.WATER_MOVEMENT_EFFICIENCY);
        if (water != null && water.hasModifier(SWIM)) water.removeModifier(SWIM);
    }

    void tick(ServerPlayer p, String wing) {
        if (wing.equals("wing_07") && p.isSwimming() && p.isSprinting() && p.isInWater()) {
            var water = p.getAttribute(Attributes.WATER_MOVEMENT_EFFICIENCY);
            if (water != null && water.getBaseValue() == 0
                    && water.getModifiers().stream().allMatch(m -> m.id().equals(SWIM))) {
                double k = efficiency(p.getAttributeValue(Attributes.MOVEMENT_SPEED),
                        WingTrial.scalar(p, SWIM_SPEED, 1), p.onGround());
                if (k > 0) {
                    var mod = new AttributeModifier(SWIM, k, AttributeModifier.Operation.ADD_VALUE);
                    if (!mod.equals(water.getModifier(SWIM))) water.addOrUpdateTransientModifier(mod);
                    return;
                }
            }
        }
        clear(p);
        if (wing.equals("wing_09")) eggs(p);
        else reset();
    }

    @SuppressWarnings("unchecked")
    private void eggs(ServerPlayer p) {
        // Cobbreeding 2.4.1 updates its TIMER by 20, or by 40 for an incubator ability.
        // Never rewrite the hatch event or stack the 40-tick ability.
        var timer = (DataComponentType<Integer>) BuiltInRegistries.DATA_COMPONENT_TYPE.get(
                ResourceLocation.fromNamespaceAndPath("cobbreeding","timer"));
        if (timer == null) return;
        var current = p.position();
        double distance = last == null ? 0 : current.distanceToSqr(last);
        last = current;
        boolean walking = p.onGround() && distance > .0001 && distance < 1 && !p.isPassenger();
        var next = new IdentityHashMap<ItemStack,Integer>();
        for (var stack : p.getInventory().items) {
            if (stack.isEmpty() || !stack.getItem().getClass().getName().equals("ludichat.cobbreeding.PokemonEgg")) continue;
            Integer left = stack.get(timer);
            if (left == null || left <= 0) continue;
            if (walking && timers.getOrDefault(stack,left) - left == 20) {
                int extra = (int)Math.floor(WingTrial.scalar(p, EGG_PROGRESS, 20) - 20);
                if (extra > 0) {
                    left = Math.max(1, left - extra);
                    stack.set(timer, left);
                    p.getInventory().setChanged();
                }
            }
            next.put(stack,left);
        }
        timers.clear();
        timers.putAll(next);
    }
}
