package gg.calvos.craft.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import gg.calvos.craft.cliente.Creativo;
import gg.calvos.craft.cliente.PestanasPropias;
import gg.calvos.craft.cliente.Recipiente;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.CreativeModeTab;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** El modo creativo con nuestro marco: las clases de objetos, dentro de la ventana (cliente/Creativo.java). */
@Mixin(CreativeModeInventoryScreen.class)
abstract class CreativeModeInventoryScreenMixin implements Creativo.Interior {
	@Shadow
	private static CreativeModeTab selectedTab;
	@Shadow
	private EditBox searchBox;
	@Shadow
	private boolean hasClickedOutside;

	@Shadow
	protected abstract void selectTab(CreativeModeTab cual);

	@Override
	public CreativeModeTab calvoscraft$elegida() {
		return selectedTab;
	}

	@Override
	public EditBox calvoscraft$busca() {
		return this.searchBox;
	}

	@Unique
	private AbstractContainerScreen<?> calvoscraft$yo() {
		return (AbstractContainerScreen<?>) (Object) this;
	}

	@Unique
	private boolean calvoscraft$lleva() {
		return Recipiente.lleva(this.calvoscraft$yo());
	}

	/** Si la pestaña de la última vez ya no está, la lista que la sustituye se queda vacía hasta que se pulsa otra. */
	@Inject(method = "init", at = @At("TAIL"))
	private void calvoscraft$llenar(CallbackInfo ci) {
		if (this.calvoscraft$lleva() && selectedTab.getType() == CreativeModeTab.Type.CATEGORY && ((CreativeModeInventoryScreen) (Object) this).getMenu().items.isEmpty()) {
			this.selectTab(selectedTab);
		}
	}

	@Inject(method = "selectTab", at = @At("TAIL"))
	private void calvoscraft$releer(CreativeModeTab t, CallbackInfo ci) {
		if (PestanasPropias.es(t)) {
			PestanasPropias.repartir(((CreativeModeInventoryScreen) (Object) this).getMenu());
		}
		Recipiente.releer(this.calvoscraft$yo());
		Creativo.colocar(this.calvoscraft$yo());
	}

	// Cada clase, en su sitio nuevo: dónde se pulsa, qué dice y cómo se ve. Las que están en otra página ya las descarta Fabric.

	@Inject(method = "checkTabClicked", at = @At("HEAD"), cancellable = true)
	private void calvoscraft$pulsada(CreativeModeTab t, double x, double y, CallbackInfoReturnable<Boolean> ci) {
		if (this.calvoscraft$lleva()) {
			ci.setReturnValue(Creativo.visible(this.calvoscraft$yo(), t) && Creativo.encima(this.calvoscraft$yo(), t, x, y));
		}
	}

	@Inject(method = "checkTabHovering", at = @At("HEAD"), cancellable = true)
	private void calvoscraft$senalada(GuiGraphicsExtractor g, CreativeModeTab t, int x, int y, CallbackInfoReturnable<Boolean> ci) {
		if (this.calvoscraft$lleva()) {
			ci.setReturnValue(Creativo.visible(this.calvoscraft$yo(), t) && Creativo.rotulo(g, this.calvoscraft$yo(), t, x, y));
		}
	}

	@Inject(method = "extractTabButton", at = @At("HEAD"), cancellable = true)
	private void calvoscraft$clase(GuiGraphicsExtractor g, int raton, int altura, CreativeModeTab t, CallbackInfo ci) {
		if (this.calvoscraft$lleva()) {
			if (Creativo.visible(this.calvoscraft$yo(), t)) {
				Creativo.clase(g, this.calvoscraft$yo(), t, t == selectedTab, raton, altura);
			}
			ci.cancel();
		}
	}

	/** Nuestro marco es más grande que el dibujo del juego, y dentro de él no se suelta nada. */
	@Inject(method = "hasClickedOutside", at = @At("HEAD"), cancellable = true)
	private void calvoscraft$fuera(double x, double y, int izquierda, int arriba, CallbackInfoReturnable<Boolean> ci) {
		if (this.calvoscraft$lleva()) {
			this.hasClickedOutside = !Recipiente.dentro(this.calvoscraft$yo(), x, y);
			ci.setReturnValue(this.hasClickedOutside);
		}
	}

	/** La barra acaba donde acaba la lista. */
	@ModifyExpressionValue(method = {"insideScrollbar", "mouseDragged", "extractBackground"}, at = @At(value = "CONSTANT", args = "intValue=112"))
	private int calvoscraft$barra(int alto) {
		return this.calvoscraft$lleva() ? Creativo.LISTA : alto;
	}

	/** Y está más a la derecha, en el margen. */
	@ModifyExpressionValue(method = "insideScrollbar", at = @At(value = "CONSTANT", args = "intValue=175"))
	private int calvoscraft$agarre(int x) {
		return this.calvoscraft$lleva() ? Creativo.AGARRE : x;
	}

	@WrapOperation(method = "extractBackground", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/screens/inventory/InventoryScreen;extractEntityInInventoryFollowsMouse(Lnet/minecraft/client/gui/GuiGraphicsExtractor;IIIIIFFFLnet/minecraft/world/entity/LivingEntity;)V"))
	private void calvoscraft$retrato(GuiGraphicsExtractor g, int x0, int y0, int x1, int y1, int talla, float baja, float raton, float altura, LivingEntity quien, Operation<Void> original) {
		int[] m = Creativo.retrato(this.calvoscraft$yo());
		if (m == null) {
			original.call(g, x0, y0, x1, y1, talla, baja, raton, altura, quien);
		} else {
			original.call(g, m[0], m[1], m[2], m[3], 26, .35F, raton, altura, quien);
		}
	}

	@WrapOperation(method = "extractRenderState", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;setTooltipForNextFrame(Lnet/minecraft/client/gui/Font;Lnet/minecraft/network/chat/Component;II)V"))
	private void calvoscraft$eliminar(GuiGraphicsExtractor g, Font letra, Component texto, int x, int y, Operation<Void> original) {
		if (this.calvoscraft$lleva()) {
			g.setComponentTooltipForNextFrame(letra, Creativo.AVISO, x, y);
		} else {
			original.call(g, letra, texto, x, y);
		}
	}
}
