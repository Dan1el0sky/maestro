package dev.bot.mixin;

import com.mojang.brigadier.context.StringRange;
import com.mojang.brigadier.suggestion.Suggestion;
import com.mojang.brigadier.suggestion.Suggestions;
import dev.bot.client.BotClient;
import dev.bot.client.Items;
import dev.bot.core.Command;
import dev.bot.core.Completion;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import net.minecraft.client.gui.components.CommandSuggestions;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.util.FormattedCharSequence;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Shows the game's own suggestion dropdown for @ commands. */
@Mixin(CommandSuggestions.class)
public abstract class CommandSuggestionsMixin {
    @Shadow @Final EditBox input;
    @Shadow @Final private List<FormattedCharSequence> commandUsage;
    @Shadow private CompletableFuture<Suggestions> pendingSuggestions;
    @Shadow private CommandSuggestions.SuggestionsList suggestions;
    @Shadow private boolean allowSuggestions;
    @Shadow boolean keepSuggestions;

    @Shadow
    public abstract void showSuggestions(boolean narrateFirst);

    @Inject(method = "updateCommandInfo", at = @At("HEAD"), cancellable = true)
    private void completeBotCommands(CallbackInfo ci) {
        String line = input.getValue();
        if (!line.startsWith(Command.PREFIX)) {
            return;
        }
        ci.cancel();
        // true while you are stepping through the list with the arrows or Tab
        if (keepSuggestions) {
            return;
        }
        input.setSuggestion(null);
        suggestions = null;
        commandUsage.clear();

        String typed = line.substring(0, input.getCursorPosition());
        if (typed.isEmpty()) {
            return;
        }
        Completion.Result result = Completion.complete(typed, Items.allNames(), BotClient.SETTINGS.throwList());
        // built by hand because the usual builder sorts by alphabet, and best matches should come first
        StringRange range = StringRange.between(result.start(), typed.length());
        pendingSuggestions = CompletableFuture.completedFuture(new Suggestions(range,
                result.options().stream().map(option -> new Suggestion(range, option)).toList()));
        if (allowSuggestions) {
            showSuggestions(false);
        }
    }
}
