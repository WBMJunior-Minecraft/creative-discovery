package net.wbmjunior.creativediscovery.util;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;

/**
 * Plain-text messages. Players without the mod can join a server that runs it,
 * so translation keys would show up raw for them.
 */
public final class Messages {
    private Messages() {}

    public static MutableComponent success(String text, Object... args) {
        return Component.literal(text.formatted(args)).withStyle(ChatFormatting.GREEN);
    }

    public static MutableComponent error(String text, Object... args) {
        return Component.literal(text.formatted(args)).withStyle(ChatFormatting.RED);
    }

    public static MutableComponent info(String text, Object... args) {
        return Component.literal(text.formatted(args)).withStyle(ChatFormatting.GRAY);
    }

    /** A clickable [label] that runs a command, for example [Accept]. */
    public static MutableComponent button(String label, String command, ChatFormatting color) {
        return Component.literal("[" + label + "]").withStyle(style -> style
                .withColor(color)
                .withBold(true)
                .withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, command))
                .withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, Component.literal(command))));
    }
}
