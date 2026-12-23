package net.wbmjunior.creativediscovery.util;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.server.level.ServerPlayer;

import java.util.function.Predicate;

/** Permission checks. For now these use vanilla operator levels; a permissions-mod hook comes later. */
public final class Perms {
    private Perms() {}

    /** Operators (level 2, the level of /gamemode and /tp). */
    public static final Predicate<CommandSourceStack> OP = Perms::isOp;

    public static boolean isOp(CommandSourceStack source) {
        return source.hasPermission(Commands.LEVEL_GAMEMASTERS);
    }

    public static boolean isOp(ServerPlayer player) {
        return player.hasPermissions(Commands.LEVEL_GAMEMASTERS);
    }
}
