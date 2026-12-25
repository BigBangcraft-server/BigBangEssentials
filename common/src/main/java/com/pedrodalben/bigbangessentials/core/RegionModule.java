package com.pedrodalben.bigbangessentials.core;

import net.minecraft.commands.CommandSourceStack;

/** Optional platform service used by both module and global admin commands. */
public interface RegionModule {
    boolean reload(CommandSourceStack source);
    String describe(CommandSourceStack source);
}
