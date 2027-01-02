package gg.calvos.craft.mixin.jei;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import gg.calvos.craft.cliente.Recetario;
import mezz.jei.common.util.ImmutableRect2i;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/** La llave inglesa de JEI no abre nada en el modpack: escribía en el chat que falta otro mod. Su sitio es del buscador. Con la lista oculta se queda, con otro dibujo, para volver a mostrarla ({@link ConfigButtonControllerMixin}). */
@Pseudo
@Mixin(targets = "mezz.jei.gui.overlay.IngredientListOverlayLayout$Layout", remap = false)
abstract class IngredientListOverlayLayoutMixin {
	@ModifyArg(method = "getSearchAndConfigAreas(ZLmezz/jei/common/util/ImmutableRect2i;)Lmezz/jei/gui/overlay/IngredientListOverlayLayout$SearchAndConfigAreas;", at = @At(value = "INVOKE", target = "Lmezz/jei/common/util/ImmutableRect2i;cropRight(I)Lmezz/jei/common/util/ImmutableRect2i;"))
	private int calvoscraft$entero(int boton) {
		return Recetario.conLista() ? 0 : boton;
	}

	@ModifyExpressionValue(method = "getSearchAndConfigAreas(ZLmezz/jei/common/util/ImmutableRect2i;)Lmezz/jei/gui/overlay/IngredientListOverlayLayout$SearchAndConfigAreas;", at = @At(value = "INVOKE", target = "Lmezz/jei/common/util/ImmutableRect2i;keepRight(I)Lmezz/jei/common/util/ImmutableRect2i;"))
	private ImmutableRect2i calvoscraft$sinLlave(ImmutableRect2i boton) {
		return Recetario.conLista() ? ImmutableRect2i.EMPTY : boton;
	}
}
