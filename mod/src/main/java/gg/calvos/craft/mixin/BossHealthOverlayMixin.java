package gg.calvos.craft.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import gg.calvos.craft.cliente.Rotulos;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.BossHealthOverlay;
import net.minecraft.client.gui.components.LerpingBossEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.BossEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;

/** Las barras de arriba, con nuestro diseño. Se cambian una a una, sin tocar el recorrido: Jade mira ahí dónde acaban para ponerse debajo. */
@Mixin(BossHealthOverlay.class)
abstract class BossHealthOverlayMixin {
	@WrapOperation(method = "extractRenderState", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/components/BossHealthOverlay;extractBar(Lnet/minecraft/client/gui/GuiGraphicsExtractor;IILnet/minecraft/world/BossEvent;)V"))
	private void calvoscraft$barra(BossHealthOverlay yo, GuiGraphicsExtractor g, int x, int y, BossEvent b, Operation<Void> original) {
		if (Rotulos.propia(b)) {
			Rotulos.barra(g, b, y - 9);
		} else {
			original.call(yo, g, x, y, b);
		}
	}

	@WrapOperation(method = "extractRenderState", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;text(Lnet/minecraft/client/gui/Font;Lnet/minecraft/network/chat/Component;III)V"))
	private void calvoscraft$nombre(GuiGraphicsExtractor g, Font letra, Component nombre, int x, int y, int color, Operation<Void> original, @Local LerpingBossEvent b) {
		if (!Rotulos.propia(b)) {
			original.call(g, letra, nombre, x, y, color);
		}
	}

	/** Lo que baja la siguiente: 10 y lo que mide la letra. */
	@ModifyConstant(method = "extractRenderState", constant = @Constant(intValue = 10))
	private int calvoscraft$paso(int diez, @Local(argsOnly = true) GuiGraphicsExtractor g, @Local LerpingBossEvent b) {
		return Rotulos.propia(b) ? Rotulos.paso(g, b) - 9 : diez;
	}
}
