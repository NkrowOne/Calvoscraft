package gg.calvos.craft.mixin;

import eu.pb4.polymer.virtualentity.api.ElementHolder;
import eu.pb4.polymer.virtualentity.api.attachment.BlockAwareAttachment;
import eu.pb4.polymer.virtualentity.api.attachment.HolderAttachment;
import gg.calvos.craft.ciudad.Muebles;
import gg.calvos.craft.ciudad.Senales;
import gg.calvos.craft.juego.Entradas;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** El modelo flotante de un mueble no se manda a quien ya lo recibe como bloque normal: lo vería como un cubo rosa. Los carteles eligen ellos a quién. */
@Mixin(value = ElementHolder.class, remap = false)
abstract class ElementHolderMixin {
	@Shadow
	public abstract HolderAttachment getAttachment();

	@Inject(method = "startWatching(Lnet/minecraft/server/network/ServerGamePacketListenerImpl;)Z", at = @At("HEAD"), cancellable = true)
	private void calvoscraft$sinModelo(ServerGamePacketListenerImpl jugador, CallbackInfoReturnable<Boolean> r) {
		if (this.getAttachment() instanceof BlockAwareAttachment b && Muebles.sinModelos(jugador.getPacketContext()) && Muebles.normal(b.getBlockState()) != null && !((Object) this instanceof Entradas.Letras) && !(b.getBlockState().getBlock() instanceof Senales)) {
			r.setReturnValue(false);
		}
	}
}
