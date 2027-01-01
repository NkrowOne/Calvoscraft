package gg.calvos.craft.mixin.jei;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import gg.calvos.craft.cliente.Recetario;
import mezz.jei.common.util.ImmutableRect2i;
import mezz.jei.gui.overlay.bookmarks.BookmarkOverlay;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

/** Los dos botones de la esquina de abajo, a la derecha del icono del chat de voz: tapaban si tienes el micrófono silenciado. */
@Pseudo
@Mixin(value = BookmarkOverlay.class, remap = false)
abstract class BookmarkOverlayMixin {
	@ModifyExpressionValue(method = "updateBounds(Lmezz/jei/api/gui/handlers/IGuiProperties;Ljava/util/Set;)V", at = @At(value = "INVOKE", target = "Lmezz/jei/common/util/ImmutableRect2i;keepLeft(I)Lmezz/jei/common/util/ImmutableRect2i;"))
	private ImmutableRect2i calvoscraft$junto(ImmutableRect2i boton) {
		return Recetario.activo() && boton.x() < Recetario.VOZ ? boton.moveRight(Recetario.VOZ - boton.x()) : boton;
	}
}
