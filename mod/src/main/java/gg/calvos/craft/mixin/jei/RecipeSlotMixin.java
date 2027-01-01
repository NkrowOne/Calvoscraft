package gg.calvos.craft.mixin.jei;

import gg.calvos.craft.cliente.Recetario;
import mezz.jei.api.gui.builder.ITooltipBuilder;
import mezz.jei.api.gui.ingredient.IRecipeSlotView;
import mezz.jei.common.util.ImmutableRect2i;
import mezz.jei.library.gui.ingredients.RecipeSlot;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Cada ingrediente de una receta: si no lo llevas, en rojo y con una exclamación ({@link Recetario#losQueFaltan}). */
@Pseudo
@Mixin(value = RecipeSlot.class, remap = false)
abstract class RecipeSlotMixin {
	@Shadow private ImmutableRect2i rect;
	@Unique private boolean calvoscraft$falta;

	@Inject(method = "draw(Lnet/minecraft/client/gui/GuiGraphicsExtractor;Z)V", at = @At(value = "INVOKE", target = "Lmezz/jei/library/gui/ingredients/RecipeSlot;getDisplayedSlotIngredient()Ljava/util/Optional;"))
	private void calvoscraft$rojo(GuiGraphicsExtractor g, boolean encima, CallbackInfo ci) {
		this.calvoscraft$falta = Recetario.falta((IRecipeSlotView) this);
		if (this.calvoscraft$falta) {
			Recetario.rojo(g, this.rect.getX(), this.rect.getY());
		}
	}

	@Inject(method = "draw(Lnet/minecraft/client/gui/GuiGraphicsExtractor;Z)V", at = @At("RETURN"))
	private void calvoscraft$signo(GuiGraphicsExtractor g, boolean encima, CallbackInfo ci) {
		if (this.calvoscraft$falta) {
			Recetario.signo(g, this.rect.getX(), this.rect.getY());
		}
	}

	/** El «#» de los ingredientes que admiten varios objetos no se entendía, y ya se ve que van cambiando. */
	@Inject(method = "drawCandidatesBadge", at = @At("HEAD"), cancellable = true)
	private void calvoscraft$sinAlmohadilla(GuiGraphicsExtractor g, CallbackInfo ci) {
		if (Recetario.activo()) {
			ci.cancel();
		}
	}

	@Inject(method = "addTooltip", at = @At("RETURN"))
	private void calvoscraft$consejo(ITooltipBuilder texto, CallbackInfo ci) {
		if (this.calvoscraft$falta) {
			texto.add(Component.literal("Te falta").withStyle(ChatFormatting.RED));
		}
	}
}
