package dev.bot.client;

import dev.bot.core.Brand;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

/** Messages that only you can see. */
public final class Chat {
    private Chat() {
    }

    public static void say(String message) {
        var player = Minecraft.getInstance().player;
        if (player != null) {
            player.displayClientMessage(
                    Component.literal("[" + Brand.NAME + "] ").withStyle(ChatFormatting.AQUA)
                            .append(Component.literal(message).withStyle(ChatFormatting.WHITE)),
                    false);
        }
    }
}
