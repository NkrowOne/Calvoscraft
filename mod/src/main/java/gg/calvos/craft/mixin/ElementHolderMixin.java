package gg.calvos.craft.mixin;

import eu.pb4.polymer.virtualentity.api.ElementHolder;
import eu.pb4.polymer.virtualentity.api.attachment.BlockAwareAttachment;
import eu.pb4.polymer.virtualentity.api.attachment.BlockBoundAttachment;
import eu.pb4.polymer.virtualentity.api.attachment.HolderAttachment;
import eu.pb4.polymer.virtualentity.api.elements.ItemDisplayElement;
import eu.pb4.polymer.virtualentity.api.elements.VirtualElement;
import gg.calvos.craft.Bedrock;
import gg.calvos.craft.ciudad.MuebleBedrock;
import gg.calvos.craft.ciudad.Muebles;
import gg.calvos.craft.ciudad.Senales;
import gg.calvos.craft.juego.Entradas;
import gg.calvos.craft.juego.Expositor;
import java.util.List;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Las figuras que dibujan un bloque: a quién se le mandan y cómo se llaman. */
@Mixin(value = ElementHolder.class, remap = false)
abstract class ElementHolderMixin {
	@Shadow
	public abstract HolderAttachment getAttachment();

	@Shadow
	public abstract List<VirtualElement> getElements();

	/** Al crear las piezas aún no se sabe de qué bloque son: reciben su nombre cuando alguien va a verlas o si se añaden después. */
	@Inject(method = "startWatching(Lnet/minecraft/server/network/ServerGamePacketListenerImpl;)Z", at = @At("HEAD"))
	private void calvoscraft$conNombre(ServerGamePacketListenerImpl jugador, CallbackInfoReturnable<Boolean> r) {
		this.getElements().forEach(ElementHolderMixin::calvoscraft$nombrar);
	}

	@Inject(method = "addElementWithoutUpdates", at = @At("RETURN"))
	private void calvoscraft$conNombre(VirtualElement pieza, CallbackInfoReturnable<Boolean> r) {
		calvoscraft$nombrar(pieza);
	}

	@Unique
	private static void calvoscraft$nombrar(VirtualElement pieza) {
		if (pieza instanceof ItemDisplayElement e) {
			e.setItem(e.getItem());
		}
	}

	/** El modelo flotante de un mueble no se manda a quien ya lo recibe como bloque normal: lo vería como un cubo rosa. Los carteles eligen ellos a quién. */
	@Inject(method = "startWatching(Lnet/minecraft/server/network/ServerGamePacketListenerImpl;)Z", at = @At("HEAD"), cancellable = true)
	private void calvoscraft$sinModelo(ServerGamePacketListenerImpl jugador, CallbackInfoReturnable<Boolean> r) {
		if (this.getAttachment() instanceof BlockAwareAttachment b && Muebles.sinModelos(jugador.getPacketContext()) && Muebles.normal(b.getBlockState()) != null && !((Object) this instanceof Entradas.Letras) && !((Object) this instanceof Expositor.Vista) && !(b.getBlockState().getBlock() instanceof Senales)
			&& !(Bedrock.es(jugador.player) && MuebleBedrock.poner((ElementHolder) (Object) this, b.getBlockState()))) {
			r.setReturnValue(false);
		}
	}

	@Inject(method = "notifyUpdate", at = @At("RETURN"))
	private void calvoscraft$otroEstado(HolderAttachment.UpdateType tipo, CallbackInfo c) {
		if (tipo == BlockBoundAttachment.BLOCK_STATE_UPDATE && this.getAttachment() instanceof BlockAwareAttachment b) {
			MuebleBedrock.cambiar((ElementHolder) (Object) this, b.getBlockState());
		}
	}
}
