package gg.calvos.craft.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import gg.calvos.craft.cliente.Efectos;
import gg.calvos.craft.cliente.Recipiente;
import java.util.Collection;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.EffectsInInventory;
import net.minecraft.world.effect.MobEffectInstance;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Los efectos, dentro del inventario o al lado de las demás ventanas que llevan nuestro marco, y con su mismo aspecto (cliente/Efectos.java). */
@Mixin(EffectsInInventory.class)
abstract class EffectsInInventoryMixin {
	@Shadow
	@Final
	private AbstractContainerScreen<?> screen;

	@ModifyExpressionValue(method = {"canSeeEffects", "extractRenderState"}, at = @At(value = "CONSTANT", args = "intValue=2"))
	private int calvoscraft$separa(int cuanto) {
		return Recipiente.lleva(this.screen) ? Efectos.SEPARA : cuanto;
	}

	/** En el inventario van dentro de la ventana, y siempre se ven. */
	@Inject(method = "canSeeEffects", at = @At("HEAD"), cancellable = true)
	private void calvoscraft$seVen(CallbackInfoReturnable<Boolean> ci) {
		if (Efectos.dentro(this.screen)) {
			ci.setReturnValue(true);
		}
	}

	@Inject(method = "extractRenderState", at = @At("HEAD"), cancellable = true)
	private void calvoscraft$dentro(GuiGraphicsExtractor g, int raton, int altura, CallbackInfo ci) {
		if (Efectos.dentro(this.screen)) {
			ci.cancel();
		}
	}

	@Inject(method = "extractEffects", at = @At("HEAD"), cancellable = true)
	private void calvoscraft$tarjetas(GuiGraphicsExtractor g, Collection<MobEffectInstance> efectos, int x, int paso, int raton, int altura, int cabe, CallbackInfo ci) {
		if (Recipiente.lleva(this.screen)) {
			Efectos.pintar(g, this.screen, efectos, raton, altura, cabe);
			ci.cancel();
		}
	}
}
