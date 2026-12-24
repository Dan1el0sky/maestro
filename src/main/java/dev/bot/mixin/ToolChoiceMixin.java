package dev.bot.mixin;

import dev.bot.client.BotClient;
import dev.bot.client.task.Actions;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.phys.BlockHitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Watches blocks being broken and placed while an order is running, and has the last word on which
 * tool breaks them.
 */
@Mixin(MultiPlayerGameMode.class)
public abstract class ToolChoiceMixin {
    @Inject(method = {"startDestroyBlock", "continueDestroyBlock"}, at = @At("HEAD"))
    private void chooseTool(BlockPos pos, Direction face, CallbackInfoReturnable<Boolean> cir) {
        if (BotClient.ENGINE.busy()) {
            BotClient.ENGINE.worked();
            Actions.holdToolFor(pos);
        }
    }

    @Inject(method = "useItemOn", at = @At("HEAD"))
    private void placing(LocalPlayer player, InteractionHand hand, BlockHitResult hit,
            CallbackInfoReturnable<InteractionResult> cir) {
        if (BotClient.ENGINE.busy()) {
            BotClient.ENGINE.worked();
        }
    }
}
