package com.pedrodalben.bigbangessentials.items.commands;

import com.mojang.brigadier.CommandDispatcher;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.server.level.ServerPlayer;
import com.pedrodalben.bigbangessentials.config.ConfigManager;
import com.pedrodalben.bigbangessentials.util.MessageUtil;
import com.pedrodalben.bigbangessentials.util.PermissionValidator;
import com.pedrodalben.bigbangessentials.vip.VipActionGate;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Provides item repair functionality allowing players to instantly repair damaged items.
 * 
 * <p>Commands:</p>
 * <ul>
 *   <li>/repair - Repair the item in main hand</li>
 *   <li>/fix - Alias for /repair</li>
 * </ul>
 * 
 * <p>Permissions:</p>
 * <ul>
 *   <li>bigbangessentials.item.repair - Use repair commands</li>
 * </ul>
 * 
 * <p>Configuration:</p>
 * <ul>
 *   <li>commands.repair.enabled - Enable/disable repair command</li>
 * </ul>
 * 
 * <p>Features:</p>
 * <ul>
 *   <li>Instant repair of damageable items</li>
 *   <li>Works on tools, armor, weapons</li>
 *   <li>No resource cost</li>
 *   <li>Audit logging for administrative oversight</li>
 * </ul>
 */
public class RepairCommand {
    private static final Logger LOGGER = LoggerFactory.getLogger(RepairCommand.class);
    
    /**
     * Register the /repair and /fix commands.
     */
    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        // Note: Item commands use general commandsEnabled module (if implemented) + individual command check
        if (!ConfigManager.getInstance().isCommandEnabled("repair")) return;
        dispatcher.register(
            Commands.literal("repair")
                .requires(cs -> cs.getEntity() instanceof ServerPlayer)
                .executes(ctx -> {
                    PermissionValidator.PermissionResult permResult = 
                        PermissionValidator.validatePermission(ctx.getSource(), "bigbangessentials.item.repair");
                    if (!permResult.hasPermission()) {
                        ctx.getSource().sendFailure(MessageUtil.error(permResult.getErrorMessage()));
                        return 0;
                    }
                    var result = VipActionGate.repair(permResult.getPlayer(), () -> repairItem(permResult.getPlayer()));
                    if (result == VipActionGate.Outcome.BLOCKED) return 0;
                    if (result == VipActionGate.Outcome.ACTION_FAILED) {
                        ctx.getSource().sendFailure(MessageUtil.error("commands.bigbangessentials.repair.invalid_item"));
                        return 0;
                    }
                    ctx.getSource().sendSuccess(() -> MessageUtil.success("commands.bigbangessentials.repair.success"), false);
                    return 1;
                })
        );
        dispatcher.register(
            Commands.literal("fix")
                .requires(cs -> cs.getEntity() instanceof ServerPlayer)
                .executes(ctx -> {
                    PermissionValidator.PermissionResult permResult = 
                        PermissionValidator.validatePermission(ctx.getSource(), "bigbangessentials.item.repair");
                    if (!permResult.hasPermission()) {
                        ctx.getSource().sendFailure(MessageUtil.error(permResult.getErrorMessage()));
                        return 0;
                    }
                    var result = VipActionGate.repair(permResult.getPlayer(), () -> repairItem(permResult.getPlayer()));
                    if (result == VipActionGate.Outcome.BLOCKED) return 0;
                    if (result == VipActionGate.Outcome.ACTION_FAILED) {
                        ctx.getSource().sendFailure(MessageUtil.error("commands.bigbangessentials.repair.invalid_item"));
                        return 0;
                    }
                    ctx.getSource().sendSuccess(() -> MessageUtil.success("commands.bigbangessentials.repair.success"), false);
                    return 1;
                })
        );
    }

    /**
     * Repairs the item in the player's main hand if it is damageable.
     * Logs the repair action for audit trail purposes.
     * 
     * @param player The player whose item to repair
     */
    public static boolean repairItem(ServerPlayer player) {
        var stack = player.getMainHandItem();
        if (!stack.isEmpty() && stack.isDamageableItem() && stack.getDamageValue() > 0) {
            String itemName = stack.getDisplayName().getString();
            int damageBefore = stack.getDamageValue();
            
            stack.setDamageValue(0);
            
            // Log repair action for audit trail
            LOGGER.info("Player {} repaired item: {} (damage: {} -> 0)", 
                player.getName().getString(), 
                itemName,
                damageBefore);
            return true;
        }
        return false;
    }
}
