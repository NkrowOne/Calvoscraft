package gg.calvos.craft.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import gg.calvos.craft.Marca;
import gg.calvos.craft.cliente.Rotulos;
import gg.calvos.craft.cliente.Solista;
import gg.calvos.craft.juego.Trompeta;
import java.util.Map;
import java.util.UUID;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.BossHealthOverlay;
import net.minecraft.client.gui.components.LerpingBossEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.BossEvent;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Las barras de arriba, con nuestro diseño. Se cambian una a una, sin tocar el recorrido: Jade mira ahí dónde acaban para ponerse debajo. */
@Mixin(BossHealthOverlay.class)
abstract class BossHealthOverlayMixin {
	@Shadow
	@Final
	private Map<UUID, LerpingBossEvent> events;

	/** Mientras alguien espere oír la trompeta (juego/Trompeta), el clic derecho es para tocarla aunque se le apunte a él. */
	@Inject(method = {"update", "reset"}, at = @At("TAIL"))
	private void calvoscraft$toca(CallbackInfo ci) {
		Solista.encargo(this.events.values().stream().anyMatch(b -> Marca.leer(b.getName()).containsKey(Trompeta.MARCA)));
	}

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
			Rotulos.ajena(g, letra.width(nombre), y);
		}
	}

	/** Lo que baja la siguiente: 10 y lo que mide la letra. */
	@ModifyConstant(method = "extractRenderState", constant = @Constant(intValue = 10))
	private int calvoscraft$paso(int diez, @Local(argsOnly = true) GuiGraphicsExtractor g, @Local LerpingBossEvent b) {
		return Rotulos.propia(b) ? Rotulos.paso(g, b) - 9 : diez;
	}
}
