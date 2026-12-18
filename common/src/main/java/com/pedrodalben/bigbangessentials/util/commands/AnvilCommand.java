package com.pedrodalben.bigbangessentials.util.commands;

import com.mojang.brigadier.CommandDispatcher;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.AnvilMenu;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.network.chat.Component;
import com.pedrodalben.bigbangessentials.config.ConfigManager;
import com.pedrodalben.bigbangessentials.jobs.listeners.JobsEventListener;
import com.pedrodalben.bigbangessentials.util.MessageUtil;
import com.pedrodalben.bigbangessentials.util.PermissionValidator;
import com.pedrodalben.bigbangessentials.vip.VipPortableAccess;

/**
 * Implements the /anvil command - Opens a virtual anvil GUI interface
 * Allows players to repair, rename, and combine items anywhere
 */
public class AnvilCommand {
    
    /**
     * Register the /anvil command
     */
    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        if (!ConfigManager.getInstance().isCommandEnabled("anvil")) return;
        
        dispatcher.register(
            Commands.literal("anvil")
                .requires(cs -> cs.getEntity() instanceof ServerPlayer)
                .executes(ctx -> {
                    PermissionValidator.PermissionResult permResult = 
                        PermissionValidator.validatePermission(ctx.getSource(), "bigbangessentials.anvil");
                    if (!permResult.hasPermission()) {
                        ctx.getSource().sendFailure(MessageUtil.error(permResult.getErrorMessage()));
                        return 0;
                    }
                    
                    // Get player from source
                    ServerPlayer player = (ServerPlayer) ctx.getSource().getEntity();
                    if (!VipPortableAccess.announceIfDenied(player, "bigbangessentials.anvil")) return 0;

                    // Open anvil GUI
                    openAnvilGui(player);
                    player.sendSystemMessage(MessageUtil.success("commands.bigbangessentials.anvil.opened"));
                    
                    return 1;
                })
        );
    }
    
    /**
     * Opens the anvil GUI for the player
     */
    private static void openAnvilGui(ServerPlayer player) {
        MenuProvider menuProvider = new MenuProvider() {
            @Override
            public Component getDisplayName() {
                return MessageUtil.info("commands.bigbangessentials.anvil.title");
            }
            
            @Override
            public AbstractContainerMenu createMenu(int containerId, Inventory playerInventory, Player player) {
                // Create anvil menu with virtual access (no physical anvil required)
                return new AnvilMenu(containerId, playerInventory, ContainerLevelAccess.create(player.level(), player.blockPosition())) {
                    @Override
                    public boolean stillValid(Player player) {
                        return VipPortableAccess.allowed(player, "bigbangessentials.anvil");
                    }
                    
                    @Override
                    protected boolean mayPickup(Player player, boolean hasStack) {
                        // Allow pickup if player can afford the experience cost
                        return hasStack && player.experienceLevel >= this.getCost();
                    }
                    
                    @Override
                    protected void onTake(Player player, net.minecraft.world.item.ItemStack stack) {
                        if (player instanceof ServerPlayer serverPlayer) {
                            JobsEventListener.onAnvilRepair(serverPlayer, stack);
                        }

                        // Handle experience cost and durability damage (anvils normally take damage)
                        if (!player.getAbilities().instabuild) {
                            player.giveExperienceLevels(-this.getCost());
                        }
                        
                        // Clear the input slots
                        this.inputSlots.setItem(0, net.minecraft.world.item.ItemStack.EMPTY);
                        this.inputSlots.setItem(1, net.minecraft.world.item.ItemStack.EMPTY);
                        
                        // Since this is virtual, we don't damage a physical anvil
                        this.access.execute((level, pos) -> {
                            level.levelEvent(1030, pos, 0);
                        });
                    }
                };
            }
        };
        
        player.openMenu(menuProvider);
    }
}
