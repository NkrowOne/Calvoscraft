package gg.calvos.craft.mixin;

import gg.calvos.craft.cliente.Marco;
import gg.calvos.craft.cliente.MuertePropia;
import java.util.List;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.DeathScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.GlobalPos;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** La pantalla que sale al morir, con nuestro diseño (cliente/MuertePropia.java). */
@Mixin(DeathScreen.class)
abstract class DeathScreenMixin extends Screen {
	@Shadow
	@Final
	private Component causeOfDeath;
	@Shadow
	@Final
	private boolean hardcore;
	@Shadow
	@Final
	private LocalPlayer player;
	@Shadow
	@Final
	private List<Button> exitButtons;
	@Unique
	private MuertePropia calvoscraft$nuestra;

	private DeathScreenMixin(Component titulo) {
		super(titulo);
	}

	@Inject(method = "init", at = @At("TAIL"))
	private void calvoscraft$preparar(CallbackInfo ci) {
		this.calvoscraft$nuestra = new MuertePropia(this.exitButtons, this.title, this.causeOfDeath, GlobalPos.of(this.player.level().dimension(), this.player.blockPosition()), !this.hardcore);
		this.calvoscraft$nuestra.botones().forEach(this::addRenderableWidget);
	}

	@Inject(method = "extractRenderState", at = @At("HEAD"), cancellable = true)
	private void calvoscraft$dibujar(GuiGraphicsExtractor g, int raton, int altura, float a, CallbackInfo ci) {
		if (this.calvoscraft$nuestra != null) {
			this.calvoscraft$nuestra.dibujar(g, raton, altura, a);
			ci.cancel();
		}
	}

	@Inject(method = "extractBackground", at = @At("HEAD"), cancellable = true)
	private void calvoscraft$fondo(GuiGraphicsExtractor g, int raton, int altura, float a, CallbackInfo ci) {
		if (this.calvoscraft$nuestra != null) {
			ci.cancel();
		}
	}

	/** La pregunta de antes de salir: el mismo velo y el marco de las demás. */
	@Mixin(DeathScreen.TitleConfirmScreen.class)
	abstract static class Salir {
		@Inject(method = "extractBackground", at = @At("HEAD"), cancellable = true)
		private void calvoscraft$fondo(GuiGraphicsExtractor g, int raton, int altura, float a, CallbackInfo ci) {
			MuertePropia.velo(g, 1);
			Marco.dibujar((Screen) (Object) this, g);
			ci.cancel();
		}
	}
}
