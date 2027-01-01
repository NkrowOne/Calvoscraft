package gg.calvos.craft.mixin;

import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import gg.calvos.craft.cliente.BotonesDibujados;
import gg.calvos.craft.cliente.Solista;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerInput;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Al pulsar un botón de un menú dibujado, el juego lo «cogía» hasta que contestaba el servidor: el icono saltaba al ratón. */
@Mixin(MultiPlayerGameMode.class)
abstract class MultiPlayerGameModeMixin {
	@WrapWithCondition(method = "handleContainerInput", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/inventory/AbstractContainerMenu;clicked(IILnet/minecraft/world/inventory/ContainerInput;Lnet/minecraft/world/entity/player/Player;)V"))
	private boolean calvoscraft$boton(AbstractContainerMenu menu, int hueco, int raton, ContainerInput tipo, Player quien) {
		return hueco < 0 || hueco >= menu.slots.size() || !BotonesDibujados.es(menu.getSlot(hueco));
	}

	/** Los instrumentos de viento los lleva este juego, no el servidor. */
	@Inject(method = "useItem", at = @At("HEAD"), cancellable = true)
	private void calvoscraft$sopla(Player quien, InteractionHand mano, CallbackInfoReturnable<InteractionResult> cir) {
		if (Solista.usaEnElAire(quien.getItemInHand(mano))) {
			cir.setReturnValue(InteractionResult.CONSUME);
		}
	}

	@Inject(method = "releaseUsingItem", at = @At("HEAD"), cancellable = true)
	private void calvoscraft$sujeta(Player quien, CallbackInfo ci) {
		if (Solista.sujeta()) {
			ci.cancel();
		}
	}
}
