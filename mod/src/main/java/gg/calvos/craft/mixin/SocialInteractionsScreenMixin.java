package gg.calvos.craft.mixin;

import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import gg.calvos.craft.cliente.Sociales;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.layouts.HeaderAndFooterLayout;
import net.minecraft.client.gui.layouts.LayoutElement;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.social.SocialInteractionsPlayerList;
import net.minecraft.client.gui.screens.social.SocialInteractionsScreen;
import net.minecraft.client.gui.screens.social.SocialInteractionsScreen.Page;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Las interacciones sociales se dibujan en cliente/Sociales.java, con sus botones dentro. */
@Mixin(SocialInteractionsScreen.class)
abstract class SocialInteractionsScreenMixin extends Screen implements Sociales.Ventana {
	@Shadow
	private SocialInteractionsPlayerList socialInteractionsPlayerList;
	@Shadow
	private EditBox searchBox;
	@Shadow
	private Page page;
	@Shadow
	private Button allButton;
	@Shadow
	private Button hiddenButton;
	@Shadow
	private Button blockedButton;
	@Shadow
	private Button blockingHintButton;
	@Shadow
	@Final
	private Screen lastScreen;
	@Unique
	private final Sociales.Ficha[] calvoscraft$fichas = new Sociales.Ficha[3];

	private SocialInteractionsScreenMixin(Component titulo) {
		super(titulo);
	}

	@Shadow
	protected abstract void showPage(Page cual);

	@Override
	public Page calvoscraft$pagina() {
		return this.page;
	}

	@Override
	public void calvoscraft$ver(Page cual) {
		this.socialInteractionsPlayerList.setScrollAmount(0);
		this.showPage(cual);
	}

	/** El título va en la cabecera del marco. */
	@WrapWithCondition(method = "init", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/layouts/HeaderAndFooterLayout;addTitleHeader(Lnet/minecraft/network/chat/Component;Lnet/minecraft/client/gui/Font;)V"))
	private boolean calvoscraft$sinTitulo(HeaderAndFooterLayout l, Component titulo, Font letra) {
		return !Sociales.deSerie();
	}

	/** El «Hecho» de debajo es aquí la equis de la cabecera. */
	@WrapOperation(method = "init", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/layouts/HeaderAndFooterLayout;addToFooter(Lnet/minecraft/client/gui/layouts/LayoutElement;)Lnet/minecraft/client/gui/layouts/LayoutElement;"))
	private LayoutElement calvoscraft$cerrar(HeaderAndFooterLayout l, LayoutElement hecho, Operation<LayoutElement> suya) {
		if (!Sociales.deSerie()) {
			return suya.call(l, hecho);
		}
		Sociales.cerrar(this, this.lastScreen != null);
		return hecho;
	}

	/** Las fichas, antes que el buscador, para recorrerlo todo con el tabulador en el orden en que se ve. */
	@Inject(method = "init", at = @At(value = "FIELD", target = "Lnet/minecraft/client/gui/screens/social/SocialInteractionsScreen;searchBox:Lnet/minecraft/client/gui/components/EditBox;", ordinal = 0))
	private void calvoscraft$crear(CallbackInfo ci) {
		for (Page p : Page.values()) {
			this.calvoscraft$fichas[p.ordinal()] = this.addRenderableWidget(new Sociales.Ficha(this, p));
		}
	}

	@Inject(method = "repositionElements", at = @At("TAIL"))
	private void calvoscraft$colocar(CallbackInfo ci) {
		if (Sociales.colocar(this, this.searchBox, this.blockingHintButton, new AbstractWidget[]{this.allButton, this.hiddenButton, this.blockedButton}, this.calvoscraft$fichas)) {
			Sociales.ajustar(this.socialInteractionsPlayerList, this.page);
		}
	}

	@Inject(method = "extractBackground", at = @At("TAIL"))
	private void calvoscraft$fondo(GuiGraphicsExtractor g, int raton, int altura, float a, CallbackInfo ci) {
		if (Sociales.lleva(this)) {
			Sociales.ajustar(this.socialInteractionsPlayerList, this.page);
			Sociales.fondo(g);
		}
	}

	/** El nombre del servidor y cuántos hay. */
	@WrapWithCondition(method = "extractRenderState", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;text(Lnet/minecraft/client/gui/Font;Lnet/minecraft/network/chat/Component;III)V"))
	private boolean calvoscraft$sinRotulo(GuiGraphicsExtractor g, Font letra, Component texto, int x, int y, int color) {
		return !Sociales.lleva(this);
	}

	@WrapOperation(method = "extractRenderState", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;centeredText(Lnet/minecraft/client/gui/Font;Lnet/minecraft/network/chat/Component;III)V"))
	private void calvoscraft$nada(GuiGraphicsExtractor g, Font letra, Component texto, int x, int y, int color, Operation<Void> suyo) {
		if (Sociales.lleva(this)) {
			Sociales.nada(g, this.page, !this.searchBox.getValue().isEmpty());
		} else {
			suyo.call(g, letra, texto, x, y, color);
		}
	}
}
