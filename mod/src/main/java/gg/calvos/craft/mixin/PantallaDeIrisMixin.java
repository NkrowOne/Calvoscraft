package gg.calvos.craft.mixin;

import gg.calvos.craft.cliente.GraficosDeLosMods;
import net.irisshaders.iris.gui.NavigationController;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Desde nuestro menú de gráficos, la pantalla de Iris se abre en los ajustes del paquete: la lista y la carpeta ya están en el menú. */
@Pseudo
@Mixin(targets = "net.irisshaders.iris.gui.screen.ShaderPackScreen", remap = false)
abstract class PantallaDeIrisMixin extends Screen implements GraficosDeLosMods.SoloAjustes {
	@Shadow
	private boolean optionMenuOpen;
	@Shadow
	private boolean guiHidden;
	@Shadow
	private NavigationController navigation;
	@Shadow
	private Button screenSwitchButton;
	@Shadow
	private Button openFolderButton;
	@Unique
	private boolean calvoscraft$solo;

	private PantallaDeIrisMixin(Component titulo) {
		super(titulo);
	}

	@Override
	public void calvoscraft$soloAjustes() {
		this.calvoscraft$solo = this.optionMenuOpen = true;
	}

	@Inject(method = "init", at = @At("TAIL"), require = 0)
	private void calvoscraft$sinLista(CallbackInfo ci) {
		if (this.calvoscraft$solo && this.optionMenuOpen && !this.guiHidden) {
			this.removeWidget(this.screenSwitchButton);
			this.removeWidget(this.openFolderButton);
		}
	}

	@Inject(method = "keyPressed", at = @At("HEAD"), cancellable = true, require = 0)
	private void calvoscraft$escape(KeyEvent e, CallbackInfoReturnable<Boolean> cir) {
		if (this.calvoscraft$solo && this.optionMenuOpen && !this.guiHidden && e.isEscape() && (this.navigation == null || !this.navigation.hasHistory())) {
			this.onClose();
			cir.setReturnValue(true);
		}
	}
}
