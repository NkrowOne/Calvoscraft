package rodaje.mixin;

import com.mojang.authlib.GameProfile;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;
import net.minecraft.client.resources.SkinManager;
import net.minecraft.world.entity.player.PlayerSkin;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import rodaje.cliente.Aspectos;

@Mixin(SkinManager.class)
abstract class SkinMixin {
	@Inject(method = "createLookup", at = @At("HEAD"), cancellable = true)
	private void rodaje$buscar(GameProfile p, boolean segura, CallbackInfoReturnable<Supplier<PlayerSkin>> cir) {
		PlayerSkin s = Aspectos.de(p.name());
		if (s != null) {
			cir.setReturnValue(() -> s);
		}
	}

	@Inject(method = "get", at = @At("HEAD"), cancellable = true)
	private void rodaje$dar(GameProfile p, CallbackInfoReturnable<CompletableFuture<Optional<PlayerSkin>>> cir) {
		PlayerSkin s = Aspectos.de(p.name());
		if (s != null) {
			cir.setReturnValue(CompletableFuture.completedFuture(Optional.of(s)));
		}
	}
}
