package gg.calvos.craft.mixin;

import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import gg.calvos.craft.cliente.Progresos;
import java.util.Collection;
import java.util.Iterator;
import java.util.Map;
import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.layouts.HeaderAndFooterLayout;
import net.minecraft.client.gui.layouts.LayoutElement;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.advancements.AdvancementTab;
import net.minecraft.client.gui.screens.advancements.AdvancementsScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** La ventana de progresos se dibuja en cliente/Progresos.java, con sus categorías dentro. */
@Mixin(AdvancementsScreen.class)
abstract class AdvancementsScreenMixin {
	@Unique
	private static final Identifier CALVOSCRAFT$MINECRAFT = Identifier.withDefaultNamespace("story/root");
	@Shadow
	private int leftPos;
	@Shadow
	private int topPos;
	@Shadow
	@Final
	private Map<AdvancementHolder, AdvancementTab> tabs;
	@Shadow
	private AdvancementTab selectedTab;
	@Shadow
	@Final
	private Screen lastScreen;

	/** El título va en la cabecera del marco. */
	@WrapWithCondition(method = "init", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/layouts/HeaderAndFooterLayout;addTitleHeader(Lnet/minecraft/network/chat/Component;Lnet/minecraft/client/gui/Font;)V"))
	private boolean calvoscraft$sinTitulo(HeaderAndFooterLayout l, Component titulo, Font letra) {
		return !Progresos.deSerie();
	}

	/** El «Hecho» de debajo es aquí la equis de la cabecera. */
	@WrapOperation(method = "init", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/layouts/HeaderAndFooterLayout;addToFooter(Lnet/minecraft/client/gui/layouts/LayoutElement;)Lnet/minecraft/client/gui/layouts/LayoutElement;"))
	private LayoutElement calvoscraft$cerrar(HeaderAndFooterLayout l, LayoutElement hecho, Operation<LayoutElement> suya) {
		if (!Progresos.deSerie()) {
			return suya.call(l, hecho);
		}
		Progresos.cerrar((Screen) (Object) this, this.lastScreen != null);
		return hecho;
	}

	/** La primera vez se abre por «Minecraft»: el orden lo pone el servidor, y delante podía ir una categoría con un solo progreso. */
	@WrapOperation(method = {"init", "onAdvancementsUpdated"}, at = @At(value = "INVOKE", target = "Ljava/util/Collection;iterator()Ljava/util/Iterator;"))
	private Iterator<AdvancementTab> calvoscraft$primera(Collection<AdvancementTab> todas, Operation<Iterator<AdvancementTab>> suyo) {
		Iterator<AdvancementTab> una = this.tabs.entrySet().stream().filter(t -> t.getKey().id().equals(CALVOSCRAFT$MINECRAFT)).map(Map.Entry::getValue).iterator();
		return Progresos.deSerie() && una.hasNext() ? una : suyo.call(todas);
	}

	@Inject(method = "repositionElements", at = @At("TAIL"))
	private void calvoscraft$colocar(CallbackInfo ci) {
		int[] mapa = Progresos.colocar((Screen) (Object) this);
		if (mapa != null) {
			// El juego cuenta desde la esquina de su ventana, y su mapa empieza a 9 y 18 puntos de ella.
			this.leftPos = mapa[0] - 9;
			this.topPos = mapa[1] - 18;
			this.tabs.values().forEach(t -> ((Progresos.Categoria) t).calvoscraft$recolocar());
		}
	}

	@Inject(method = "extractInside", at = @At("HEAD"), cancellable = true)
	private void calvoscraft$dentro(GuiGraphicsExtractor g, CallbackInfo ci) {
		if (Progresos.lleva((Screen) (Object) this)) {
			ci.cancel();
		}
	}

	@Inject(method = "extractWindow", at = @At("HEAD"), cancellable = true)
	private void calvoscraft$ventana(GuiGraphicsExtractor g, int x, int y, CallbackInfo ci) {
		if (Progresos.lleva((Screen) (Object) this)) {
			Progresos.pintar(g, this.tabs.values(), this.selectedTab, x, y);
			ci.cancel();
		}
	}

	@Inject(method = "extractTooltips", at = @At("HEAD"), cancellable = true)
	private void calvoscraft$fichas(GuiGraphicsExtractor g, int x, int y, CallbackInfo ci) {
		if (Progresos.lleva((Screen) (Object) this)) {
			ci.cancel();
		}
	}

	@WrapOperation(method = "mouseClicked", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/screens/advancements/AdvancementTab;isMouseOver(IIDD)Z"))
	private boolean calvoscraft$categoria(AdvancementTab t, int x0, int y0, double x, double y, Operation<Boolean> suya) {
		return Progresos.lleva((Screen) (Object) this) ? Progresos.encima(t, x, y) : suya.call(t, x0, y0, x, y);
	}
}
