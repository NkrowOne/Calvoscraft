package gg.calvos.craft.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mojang.blaze3d.platform.InputConstants;
import gg.calvos.craft.cliente.BotonesDibujados;
import gg.calvos.craft.cliente.Etiqueta;
import gg.calvos.craft.cliente.MenusPropios;
import gg.calvos.craft.cliente.LucesMaquina;
import gg.calvos.craft.cliente.NocheTumba;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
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
		if (MenusPropios.es(yo)) {
			this.topPos = MenusPropios.arriba(yo, this.imageHeight);
		}
	}

	/** Un panel sin inventario: el dibujo hasta el corte y, a continuación, su borde de abajo. */
	@WrapMethod(method = "extractLabels")
	private void calvoscraft$corto(GuiGraphicsExtractor g, int x, int y, Operation<Void> dibujar) {
		if (!MenusPropios.corto((AbstractContainerScreen<?>) (Object) this)) {
			dibujar.call(g, x, y);
			return;
		}
		int corte = MenusPropios.corte((AbstractContainerScreen<?>) (Object) this), fin = this.imageHeight + 4, sube = this.imageHeight - MenusPropios.FONDO - corte;
		g.enableScissor(-40, -60, this.imageWidth + 40, corte);
		dibujar.call(g, x, y);
		g.disableScissor();
		g.pose().pushMatrix();
		g.pose().translate(0, -sube);
		g.enableScissor(-40, this.imageHeight - MenusPropios.FONDO, this.imageWidth + 40, fin);
		dibujar.call(g, x, y);
		g.disableScissor();
		g.pose().popMatrix();
	}

	@Inject(method = "extractSlot", at = @At("HEAD"), cancellable = true)
	private void calvoscraft$sinInventario(GuiGraphicsExtractor g, Slot hueco, int x, int y, CallbackInfo ci) {
		if (this.calvoscraft$quitado(hueco)) {
			ci.cancel();
		}
	}

	@Inject(method = "isHovering(Lnet/minecraft/world/inventory/Slot;DD)Z", at = @At("HEAD"), cancellable = true)
	private void calvoscraft$sinRaton(Slot hueco, double x, double y, CallbackInfoReturnable<Boolean> ci) {
		if (this.calvoscraft$quitado(hueco)) {
			ci.setReturnValue(false);
		}
	}

	@Unique
	private boolean calvoscraft$quitado(Slot hueco) {
		return hueco.container instanceof Inventory && MenusPropios.sinInventario((AbstractContainerScreen<?>) (Object) this);
	}

	/** Pulsar fuera del panel lo cierra. Con un objeto cogido no hace nada: ni se cae al suelo ni se pierde de vista. */
	@Inject(method = "mouseClicked", at = @At("HEAD"), cancellable = true)
	private void calvoscraft$fuera(MouseButtonEvent e, boolean doble, CallbackInfoReturnable<Boolean> ci) {
		AbstractContainerScreen<?> yo = (AbstractContainerScreen<?>) (Object) this;
		if (MenusPropios.es(yo) && Etiqueta.fuera(this.leftPos, this.topPos, this.imageWidth, MenusPropios.alto(yo, this.imageHeight), e.x(), e.y())) {
			if (e.button() == InputConstants.MOUSE_BUTTON_LEFT && yo.getMenu().getCarried().isEmpty()) {
				yo.onClose();
			}
			ci.setReturnValue(true);
		}
	}

	@Inject(method = "extractTooltip", at = @At("HEAD"), cancellable = true)
	private void calvoscraft$etiqueta(GuiGraphicsExtractor g, int x, int y, CallbackInfo ci) {
		if (Etiqueta.pintar((AbstractContainerScreen<?>) (Object) this, this.hoveredSlot, g, this.leftPos, this.imageWidth, y)) {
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
