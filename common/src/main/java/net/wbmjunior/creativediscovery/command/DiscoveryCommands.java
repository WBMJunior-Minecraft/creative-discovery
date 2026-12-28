package net.wbmjunior.creativediscovery.command;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.commands.arguments.ResourceLocationArgument;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.wbmjunior.creativediscovery.Discovery;
import net.wbmjunior.creativediscovery.compat.Suggestions;
import net.wbmjunior.creativediscovery.data.UnlockStore;
import net.wbmjunior.creativediscovery.util.Messages;
import net.wbmjunior.creativediscovery.util.Perms;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/**
 * /discovery            how many items you've found, and the last few
 * /discovery <player>   the same for someone else
 * Operators: unlock, unlockall, forget, reset, reload.
 */
public final class DiscoveryCommands {
    private static final int MAX_SUGGESTIONS = 200;

    private static final SuggestionProvider<CommandSourceStack> ITEMS = Suggestions.of((source, builder) -> {
        String typed = builder.getRemaining().toLowerCase(Locale.ROOT);
        int shown = 0;
        for (ResourceLocation id : BuiltInRegistries.ITEM.keySet()) {
            String full = id.toString();
            if (full.equals("minecraft:air")) continue;
            if (full.startsWith(typed) || id.getPath().startsWith(typed)) {
                builder.suggest(full);
                if (++shown >= MAX_SUGGESTIONS) break;
            }
        }
        return builder.buildFuture();
    });

    private DiscoveryCommands() {}

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("discovery")
                .executes(ctx -> progress(ctx, ctx.getSource().getPlayerOrException()))
                .then(Commands.literal("progress")
                        .executes(ctx -> progress(ctx, ctx.getSource().getPlayerOrException()))
                        .then(Commands.argument("player", EntityArgument.player())
                                .executes(ctx -> progress(ctx, EntityArgument.getPlayer(ctx, "player")))))
                .then(Commands.literal("unlock").requires(Perms.OP)
                        .then(Commands.argument("player", EntityArgument.player())
                                .then(Commands.argument("item", ResourceLocationArgument.id())
                                        .suggests(ITEMS)
                                        .executes(DiscoveryCommands::unlock))))
                .then(Commands.literal("forget").requires(Perms.OP)
                        .then(Commands.argument("player", EntityArgument.player())
                                .then(Commands.argument("item", ResourceLocationArgument.id())
                                        .suggests(ITEMS)
                                        .executes(DiscoveryCommands::forget))))
                .then(Commands.literal("unlockall").requires(Perms.OP)
                        .then(Commands.argument("player", EntityArgument.player())
                                .executes(DiscoveryCommands::unlockAll)))
                .then(Commands.literal("reset").requires(Perms.OP)
                        .then(Commands.argument("player", EntityArgument.player())
                                .executes(DiscoveryCommands::reset)))
                .then(Commands.literal("reload").requires(Perms.OP)
                        .executes(DiscoveryCommands::reload)));
    }

    private static int progress(CommandContext<CommandSourceStack> ctx, ServerPlayer player) {
        UUID key = Discovery.key(player);
        List<String> known = new ArrayList<>(UnlockStore.view(key));
        // Items from a mod that was removed stay saved, in case it comes back, but don't count.
        int found = Discovery.foundCount(key);
        String whose = UnlockStore.config().sharedDiscoveries ? "Everyone has"
                : ctx.getSource().getPlayer() == player ? "You have" : player.getName().getString() + " has";
        MutableComponent message = Messages.info("%s discovered ", whose)
                .append(Component.literal(String.format(Locale.ROOT, "%,d of %,d", found, Discovery.totalItems()))
                        .withStyle(ChatFormatting.GOLD))
                .append(Messages.info(" items."));
        if (!known.isEmpty()) {
            message.append(Messages.info(" Latest: "));
            List<String> latest = known.subList(Math.max(0, known.size() - 5), known.size());
            for (int i = latest.size() - 1; i >= 0; i--) {
                message.append(Discovery.displayName(latest.get(i)).copy().withStyle(ChatFormatting.WHITE));
                if (i > 0) message.append(Messages.info(", "));
            }
        }
        if (!Discovery.enabled()) message.append(Messages.error(" (The rules are turned off in this world.)"));
        ctx.getSource().sendSuccess(() -> message, false);
        return found;
    }

    private static String item(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        ResourceLocation id = ResourceLocationArgument.getId(ctx, "item");
        if (!BuiltInRegistries.ITEM.containsKey(id) || id.toString().equals("minecraft:air")) {
            throw new com.mojang.brigadier.exceptions.SimpleCommandExceptionType(
                    Component.literal("There's no item called " + id)).create();
        }
        return id.toString();
    }

    private static int unlock(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        ServerPlayer player = EntityArgument.getPlayer(ctx, "player");
        String id = item(ctx);
        if (!UnlockStore.add(Discovery.key(player), id)) {
            ctx.getSource().sendFailure(Messages.error("%s already has that item.", player.getName().getString()));
            return 0;
        }
        for (ServerPlayer affected : Discovery.playersUsing(ctx.getSource().getServer(), Discovery.key(player))) {
            Discovery.sync(affected);
        }
        ctx.getSource().sendSuccess(() -> Messages.success("Unlocked ")
                .append(Discovery.displayName(id))
                .append(Messages.success(" for %s.", player.getName().getString())), true);
        return 1;
    }

    private static int forget(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        ServerPlayer player = EntityArgument.getPlayer(ctx, "player");
        String id = item(ctx);
        if (!UnlockStore.has(Discovery.key(player), id)) {
            ctx.getSource().sendFailure(Messages.error("%s hasn't discovered that item.", player.getName().getString()));
            return 0;
        }
        Discovery.forget(ctx.getSource().getServer(), Discovery.key(player), List.of(id));
        ctx.getSource().sendSuccess(() -> Messages.success("%s forgot ", player.getName().getString())
                .append(Discovery.displayName(id))
                .append(Messages.success(". Any copies they held are gone.")), true);
        return 1;
    }

    private static int unlockAll(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        ServerPlayer player = EntityArgument.getPlayer(ctx, "player");
        List<String> all = new ArrayList<>();
        for (ResourceLocation id : BuiltInRegistries.ITEM.keySet()) {
            if (!id.toString().equals("minecraft:air")) all.add(id.toString());
        }
        int added = UnlockStore.addAll(Discovery.key(player), all);
        for (ServerPlayer affected : Discovery.playersUsing(ctx.getSource().getServer(), Discovery.key(player))) {
            Discovery.sync(affected);
        }
        ctx.getSource().sendSuccess(() -> Messages.success("Unlocked %,d more items for %s.", added,
                player.getName().getString()), true);
        return added;
    }

    private static int reset(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        ServerPlayer player = EntityArgument.getPlayer(ctx, "player");
        Discovery.reset(ctx.getSource().getServer(), Discovery.key(player));
        ctx.getSource().sendSuccess(() -> Messages.success(
                "%s starts over. Items they hadn't started with were taken from their inventory.",
                player.getName().getString()), true);
        return 1;
    }

    private static int reload(CommandContext<CommandSourceStack> ctx) {
        if (!UnlockStore.reloadConfig()) {
            ctx.getSource().sendFailure(Messages.error("config.json has a mistake in it, so nothing changed. The server log says where it is."));
            return 0;
        }
        Discovery.syncAll(ctx.getSource().getServer());
        ctx.getSource().sendSuccess(() -> Messages.success("Reloaded config.json for this world."), true);
        return 1;
    }
}
