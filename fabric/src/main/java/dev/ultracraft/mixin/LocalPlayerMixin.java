package dev.ultracraft.mixin;

import dev.ultracraft.Movement;
import dev.ultracraft.SneakInput;
import dev.ultracraft.Ultracraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.player.ClientInput;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.protocol.game.ServerboundPlayerInputPacket;
import net.minecraft.world.entity.player.Input;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Ctrl is V1's slide, not Steve's sprint: V1 moves by ULTRAKILL's rules, and a Minecraft sprint flag would only burn
 * hunger at V1's speeds. Left Alt (sneakKey) is merged into Input.shift after super.tick() so block/entity secondary
 * interactions see crouching without triggering creative-flight descent in aiStep().
 */
@Mixin(LocalPlayer.class)
public abstract class LocalPlayerMixin implements SneakInput {
	@Shadow public ClientInput input;
	@Shadow private Input lastSentInput;
	@Shadow @Final public ClientPacketListener connection;

	@Inject(method = "canStartSprinting", at = @At("HEAD"), cancellable = true)
	private void ultracraft$noSprint(CallbackInfoReturnable<Boolean> cir) {
		if (Ultracraft.active) cir.setReturnValue(false);
	}

	@Inject(method = "tick", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/player/AbstractClientPlayer;tick()V", shift = At.Shift.AFTER))
	private void ultracraft$sneakInputAfterSuper(CallbackInfo ci) {
		ultracraft$syncSneak(false);
	}

	@Override
	public void ultracraft$syncSneak(boolean flushPacket) {
		if (!Ultracraft.active || Movement.carried || this.input == null) return;
		boolean sneak = Ultracraft.sneakHeld();
		Input k = this.input.keyPresses;
		if (k.shift() != sneak) {
			this.input.keyPresses = new Input(k.forward(), k.backward(), k.left(), k.right(), k.jump(), sneak, k.sprint());
		}
		if (flushPacket && this.connection != null && this.connection.hasClientLoaded() && !this.lastSentInput.equals(this.input.keyPresses)) {
			this.connection.send(new ServerboundPlayerInputPacket(this.input.keyPresses));
			this.lastSentInput = this.input.keyPresses;
		}
	}
}
