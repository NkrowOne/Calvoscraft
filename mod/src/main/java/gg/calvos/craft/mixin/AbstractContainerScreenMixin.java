package gg.calvos.craft.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.platform.InputConstants;
import gg.calvos.craft.cliente.BotonesDibujados;
import gg.calvos.craft.cliente.Etiqueta;
import gg.calvos.craft.cliente.MenusPropios;
import gg.calvos.craft.cliente.Libro;
import gg.calvos.craft.cliente.LucesMaquina;
import gg.calvos.craft.cliente.NocheTumba;
import gg.calvos.craft.cliente.Probador;
import gg.calvos.craft.cliente.Recipiente;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.world.inventory.Slot;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** En los menús dibujados, el botón se ilumina entero en vez de llevar el recuadro blanco de un hueco del inventario. */
@Mixin(AbstractContainerScreen.class)
abstract class AbstractContainerScreenMixin {
	@Shadow
	protected Slot hoveredSlot;
	@Shadow
	protected int leftPos;
	@Shadow
	protected int topPos;
	@Shadow
	@Final
	protected int imageWidth;
	@Shadow
	@Final
	protected int imageHeight;

	@Inject(method = "init", at = @At("TAIL"))
	private void calvoscraft$centrar(CallbackInfo ci) {
		AbstractContainerScreen<?> yo = (AbstractContainerScreen<?>) (Object) this;
		Integer arriba = Recipiente.colocar(yo);
		if (arriba != null) {
			this.topPos = arriba;
			this.leftPos += Recipiente.corre(yo);
		} else if (MenusPropios.es(yo)) {
			this.topPos = MenusPropios.arriba(yo, this.imageHeight);
		}
	}

	/** Nuestro marco es más grande que el dibujo del juego: pulsar en él no es pulsar fuera. */
	@ModifyExpressionValue(method = {"mouseClicked", "mouseReleased"}, at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/screens/inventory/AbstractContainerScreen;hasClickedOutside(DDII)Z"))
	private boolean calvoscraft$enElMarco(boolean fuera, @Local(argsOnly = true) MouseButtonEvent e) {
		return fuera && !Recipiente.dentro((AbstractContainerScreen<?>) (Object) this, e.x(), e.y());
	}

	/** Pulsar fuera del panel lo cierra. Con un objeto cogido no hace nada: ni se cae al suelo ni se pierde de vista. */
	@Inject(method = "mouseClicked", at = @At("HEAD"), cancellable = true)
	private void calvoscraft$fuera(MouseButtonEvent e, boolean doble, CallbackInfoReturnable<Boolean> ci) {
		AbstractContainerScreen<?> yo = (AbstractContainerScreen<?>) (Object) this;
		if (MenusPropios.es(yo) && Etiqueta.fuera(this.leftPos, this.topPos, this.imageWidth, this.imageHeight, e.x(), e.y())) {
			if (e.button() == InputConstants.MOUSE_BUTTON_LEFT && yo.getMenu().getCarried().isEmpty()) {
				yo.onClose();
			}
			ci.setReturnValue(true);
		}
	}

	@Inject(method = "mouseScrolled", at = @At("HEAD"), cancellable = true)
	private void calvoscraft$rueda(double x, double y, double deLado, double cuanto, CallbackInfoReturnable<Boolean> ci) {
		if (Libro.rueda((AbstractContainerScreen<?>) (Object) this, x, y, cuanto)) {
			ci.setReturnValue(true);
		}
	}

	@Inject(method = "getHoveredSlot", at = @At("RETURN"), cancellable = true)
	private void calvoscraft$entreHuecos(double x, double y, CallbackInfoReturnable<Slot> ci) {
		if (ci.getReturnValue() == null || !ci.getReturnValue().hasItem()) {
			Slot boton = BotonesDibujados.entreHuecos((AbstractContainerScreen<?>) (Object) this, x - this.leftPos, y - this.topPos);
			if (boton != null) {
				ci.setReturnValue(boton);
			}
		}
	}

	@Inject(method = "extractTooltip", at = @At("HEAD"), cancellable = true)
	private void calvoscraft$etiqueta(GuiGraphicsExtractor g, int x, int y, CallbackInfo ci) {
		if (Etiqueta.pintar((AbstractContainerScreen<?>) (Object) this, this.hoveredSlot, g, this.leftPos, this.imageWidth, y)) {
			ci.cancel();
		}
	}

	@Inject(method = "extractSlot", at = @At("HEAD"), cancellable = true)
	private void calvoscraft$probador(GuiGraphicsExtractor g, Slot hueco, int x, int y, CallbackInfo ci) {
		if (Recipiente.oculta((AbstractContainerScreen<?>) (Object) this, hueco) || Probador.pintar(hueco.getItem(), g, this.leftPos, this.topPos)) {
			ci.cancel();
		}
	}

	@Inject(method = "extractSlotHighlightBack", at = @At("HEAD"), cancellable = true)
	private void calvoscraft$detras(GuiGraphicsExtractor g, CallbackInfo ci) {
		if (BotonesDibujados.sinRecuadro((AbstractContainerScreen<?>) (Object) this, this.hoveredSlot)) {
			ci.cancel();
		}
	}

	@Inject(method = "extractSlotHighlightFront", at = @At("HEAD"), cancellable = true)
	private void calvoscraft$delante(GuiGraphicsExtractor g, CallbackInfo ci) {
		AbstractContainerScreen<?> yo = (AbstractContainerScreen<?>) (Object) this;
		NocheTumba.pintar(yo, g);
		LucesMaquina.pintar(yo, g);
		BotonesDibujados.pintar(yo, this.hoveredSlot, g);
		if (BotonesDibujados.sinRecuadro(yo, this.hoveredSlot)) {
			ci.cancel();
		}
	}
}
