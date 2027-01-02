package gg.calvos.craft.mixin.jei;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import gg.calvos.craft.cliente.Recetario;
import java.util.Set;
import mezz.jei.api.gui.handlers.IGuiProperties;
import mezz.jei.common.util.ImmutableRect2i;
import mezz.jei.gui.bookmarks.BookmarkList;
import mezz.jei.gui.elements.IconButton;
import mezz.jei.gui.overlay.bookmarks.BookmarkOverlay;
import mezz.jei.gui.overlay.bookmarks.history.LookupHistoryOverlay;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Los dos botones de la esquina de abajo: los marcadores y las últimas consultas. Salen cuando sirven de algo, es decir, con un objeto marcado (tecla A) o con las consultas a la vista.
 * Van a la derecha del icono del chat de voz: tapaban si tienes el micrófono silenciado.
 */
@Pseudo
@Mixin(value = BookmarkOverlay.class, remap = false)
abstract class BookmarkOverlayMixin {
	@Shadow @Final private IconButton bookmarkButton;
	@Shadow @Final private IconButton historyButton;
	@Shadow @Final private BookmarkList bookmarkList;
	@Shadow @Final private LookupHistoryOverlay lookupHistoryOverlay;

	@ModifyExpressionValue(method = "updateBounds(Lmezz/jei/api/gui/handlers/IGuiProperties;Ljava/util/Set;)V", at = @At(value = "INVOKE", target = "Lmezz/jei/common/util/ImmutableRect2i;keepLeft(I)Lmezz/jei/common/util/ImmutableRect2i;"))
	private ImmutableRect2i calvoscraft$junto(ImmutableRect2i boton) {
		return Recetario.activo() && boton.x() < Recetario.VOZ ? boton.moveRight(Recetario.VOZ - boton.x()) : boton;
	}

	@Inject(method = "updateBounds(Lmezz/jei/api/gui/handlers/IGuiProperties;Ljava/util/Set;)V", at = @At("TAIL"))
	private void calvoscraft$soloSiHay(IGuiProperties pantalla, Set<ImmutableRect2i> ocupado, CallbackInfo ci) {
		if (Recetario.activo() && this.bookmarkList.isEmpty() && !this.lookupHistoryOverlay.isListDisplayed()) {
			this.bookmarkButton.updateBounds(ImmutableRect2i.EMPTY);
			this.historyButton.updateBounds(ImmutableRect2i.EMPTY);
		}
	}
}
