package com.blackgear.offlimits.core.forge.mixin.via;

import com.blackgear.offlimits.core.forge.compat.via.ViaForgeBridge;
import net.minecraft.client.player.Input;
import net.minecraft.client.player.LocalPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Capture the actual 1.16.5 input state after Input.tick() and before the
 * vanilla movement packet is sent. ViaBackwards 5.8 guessed these bits from
 * position deltas, which can disagree with the key state seen by the client.
 */
@Mixin(LocalPlayer.class)
public abstract class ViaBridgePlayerMovementMixin {
    @Inject(method = "sendPosition()V", at = @At("HEAD"))
    private void offlimits$capturePlayerInput(CallbackInfo ci) {
        if (!ViaForgeBridge.customPlayerInputEnabled()) {
            return;
        }
        LocalPlayer player = (LocalPlayer) (Object) this;
        Input input = ((ViaBridgeLocalPlayerAccessor) player).offlimits$getInput();
        if (input == null) {
            return;
        }

        int flags = 0;
        if (input.forwardImpulse > 0.0F) {
            flags |= 1;
        } else if (input.forwardImpulse < 0.0F) {
            flags |= 2;
        }
        if (input.leftImpulse > 0.0F) {
            flags |= 4;
        } else if (input.leftImpulse < 0.0F) {
            flags |= 8;
        }
        if (input.jumping) {
            flags |= 16;
        }
        if (input.shiftKeyDown) {
            flags |= 32;
        }
        if (player.isSprinting()) {
            flags |= 64;
        }

        boolean horizontalCollision =
            ((ViaBridgeEntityAccessor) player).offlimits$isHorizontalCollision();
        ViaForgeBridge.capturePlayerInput(flags, horizontalCollision);
    }

    @Inject(method = "sendPosition()V", at = @At("TAIL"))
    private void offlimits$sendTickEndAfterMovement(CallbackInfo ci) {
        ViaForgeBridge.sendClientTickEnd();
    }
}
