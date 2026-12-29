package gg.calvos.craft.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import snownee.jade.api.config.IWailaConfig;

/**
 * Los corazones de la criatura que se mira. Jade pasa de fila cada diez, aunque sobre sitio a la derecha, y monta una fila sobre otra.
 * Aquí el panel se ensancha hasta donde permite la ventana y solo entonces empieza la segunda fila; si tampoco caben en dos, sale el número.
 * Quien haya cambiado estos dos ajustes en Jade conserva los suyos: solo se sustituyen los valores de serie.
 */
@Pseudo
@Mixin(targets = "snownee.jade.impl.ui.HealthElement", remap = false)
abstract class HealthElementMixin {
	/** Los valores de serie de Jade: diez corazones por fila y el número a partir de 40 puntos de vida. */
	@Unique
	private static final int POR_FILA = 10, VIDA = 40;
	/** Con 25 por fila, las criaturas de 100 puntos, como el gólem de hierro, llenan dos filas. */
	@Unique
	private static final int TOPE = 25;
	/** A cada lado se reserva el ancho del minimapa. */
	@Unique
	private static final int MINIMAPA = 85, BORDES = 9, CORAZON = 8;

	@Shadow
	private int lineCount;

	@Unique
	private static int calvoscraft$caben() {
		float ancho = (Minecraft.getInstance().getWindow().getGuiScaledWidth() - 2 * MINIMAPA) / IWailaConfig.get().overlay().getOverlayScale();
		return Mth.clamp((int) ((ancho - BORDES) / CORAZON), POR_FILA, TOPE);
	}

	@ModifyExpressionValue(method = "<init>", at = @At(value = "INVOKE", target = "Lsnownee/jade/api/config/IPluginConfig;getInt(Lnet/minecraft/resources/Identifier;)I", ordinal = 0), require = 0)
	private int calvoscraft$hastaDosFilas(int vida) {
		return vida == VIDA ? 2 * 2 * calvoscraft$caben() : vida;
	}

	@ModifyExpressionValue(method = "<init>", at = @At(value = "INVOKE", target = "Lsnownee/jade/api/config/IPluginConfig;getInt(Lnet/minecraft/resources/Identifier;)I", ordinal = 1), require = 0)
	private int calvoscraft$llenarLaFila(int porFila) {
		return porFila == POR_FILA ? calvoscraft$caben() : porFila;
	}

	/** Dos filas se separan del todo. Con más, que solo salen si alguien lo ajusta así, se deja el solape de Jade. */
	@ModifyConstant(method = "<init>", constant = @Constant(intValue = 4), require = 0)
	private int calvoscraft$alto(int salto) {
		return this.lineCount == 2 ? 7 : salto;
	}

	@ModifyVariable(method = "extractRenderState", at = @At("STORE"), index = 16, require = 0)
	private int calvoscraft$separar(int y, @Local(index = 12) int fila) {
		return this.lineCount == 2 && fila > 0 ? y + 6 : y;
	}
}
