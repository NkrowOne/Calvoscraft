package gg.calvos.craft.mixin.jei;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import gg.calvos.craft.cliente.Colocador;
import java.util.List;
import mezz.jei.api.gui.ingredient.IRecipeSlotsView;
import mezz.jei.api.recipe.transfer.IRecipeTransferContext;
import mezz.jei.api.recipe.transfer.IRecipeTransferError;
import mezz.jei.common.network.IConnectionToServer;
import mezz.jei.common.transfer.RecipeTransferOperationsResult;
import mezz.jei.library.transfer.BasicRecipeTransferHandler;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** El botón que coloca los ingredientes de una receta: sin JEI en el servidor, los coloca {@link Colocador}. */
@Pseudo
@Mixin(value = BasicRecipeTransferHandler.class, remap = false)
abstract class BasicRecipeTransferHandlerMixin {
	@Shadow @Final private IConnectionToServer serverConnection;

	@ModifyExpressionValue(method = "transferRecipeInternal", at = @At(value = "INVOKE", target = "Lmezz/jei/common/network/IConnectionToServer;isJeiOnServer()Z"))
	private boolean calvoscraft$sinServidor(boolean esta) {
		return true;
	}

	@Inject(method = "transferRecipeInternal", at = @At(value = "INVOKE", target = "Lmezz/jei/api/recipe/transfer/IRecipeTransferInfo;requireCompleteSets(Lnet/minecraft/world/inventory/AbstractContainerMenu;Ljava/lang/Object;)Z"), cancellable = true)
	private void calvoscraft$colocar(AbstractContainerMenu menu, Object receta, IRecipeSlotsView vista, Player jugador, boolean muchas, boolean hacer, IRecipeTransferContext<?, ?> contexto,
			CallbackInfoReturnable<IRecipeTransferError> cir, @Local(ordinal = 0) List<Slot> rejilla, @Local(ordinal = 1) List<Slot> propias, @Local RecipeTransferOperationsResult lista) {
		if (!this.serverConnection.isJeiOnServer()) {
			Colocador.poner(menu, jugador, rejilla, propias, lista.results, muchas);
			cir.setReturnValue(null);
		}
	}
}
