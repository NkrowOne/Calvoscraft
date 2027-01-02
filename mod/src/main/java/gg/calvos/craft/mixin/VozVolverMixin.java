package gg.calvos.craft.mixin;

import gg.calvos.craft.cliente.FlechaVolver;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Las ventanas del chat de voz solo se dejaban con Escape, que lleva al juego. Abiertas desde otra, llevan la flecha que regresa a ella; las de elegir micrófono y altavoz ya traen su botón. */
@Pseudo
@Mixin(targets = "de.maxhenkel.voicechat.gui.VoiceChatScreenBase", remap = false)
abstract class VozVolverMixin extends Screen implements FlechaVolver.ConVuelta {
	@Shadow protected int guiLeft;
	@Shadow protected int guiTop;
	@Unique private Screen calvoscraft$desde;

	private VozVolverMixin(Component titulo) {
		super(titulo);
	}

	@Inject(method = "<init>", at = @At("RETURN"))
	private void calvoscraft$deDonde(Component titulo, int ancho, int alto, CallbackInfo ci) {
		this.calvoscraft$desde = this.getClass().getName().contains(".audiodevice.") ? null : FlechaVolver.desde(this);
	}

	@Inject(method = "init", at = @At("TAIL"))
	private void calvoscraft$flecha(CallbackInfo ci) {
		if (this.calvoscraft$desde != null) {
			this.addRenderableWidget(new FlechaVolver(() -> this.guiLeft, () -> this.guiTop, this.calvoscraft$desde));
		}
	}

	@Override
	public Screen calvoscraft$desde() {
		return this.calvoscraft$desde;
	}
}
