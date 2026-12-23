package net.wbmjunior.creativediscovery.compat;

import com.mojang.brigadier.suggestion.SuggestionProvider;
import net.minecraft.commands.CommandSourceStack;

/** Command suggestions, behind the same small class the main branch uses. */
public final class Suggestions {
    private Suggestions() {}

    public static SuggestionProvider<CommandSourceStack> of(Source source) {
        return (context, builder) -> source.suggest(context.getSource(), builder);
    }

    @FunctionalInterface
    public interface Source {
        java.util.concurrent.CompletableFuture<com.mojang.brigadier.suggestion.Suggestions> suggest(
                CommandSourceStack source, com.mojang.brigadier.suggestion.SuggestionsBuilder builder);
    }
}
