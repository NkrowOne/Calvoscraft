package gg.calvos.craft.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalBooleanRef;
import gg.calvos.craft.ciudad.Plano;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;

@Pseudo
@Mixin(targets = "de.tomalbrc.filament.decoration.DecorationItem")
abstract class DecorationItemMixin {
	/** El mod de los muebles lleva esta palabra escrita en inglés, sin traducción posible. */
	@ModifyConstant(method = "appendHoverText", constant = @Constant(stringValue = "§9Dyeable"))
	private String calvoscraft$enEspanol(String original) {
		return "§7Se puede teñir";
	}

	/** Un mueble de varios bloques tiene que caber entero en la zona donde se pone. */
	@WrapOperation(
		method = "canPlaceAt",
		at = @At(value = "INVOKE", target = "Lde/tomalbrc/filament/util/DecorationUtil;forEachRotated(Ljava/util/List;Lnet/minecraft/core/BlockPos;FLjava/util/function/Consumer;)V")
	)
	private void calvoscraft$medir(
		List<?> bloques, BlockPos centro, float giro, Consumer<BlockPos> mirar, Operation<Void> original, @Local(argsOnly = true) Level nivel, @Share("fuera") LocalBooleanRef fuera
	) {
		original.call(bloques, centro, giro, (Consumer<BlockPos>) p -> {
			mirar.accept(p);
			if (!Plano.mismaZona(nivel, centro, p)) {
				fuera.set(true);
			}
		});
	}

	@ModifyReturnValue(method = "canPlaceAt", at = @At("RETURN"))
	private boolean calvoscraft$entero(boolean puede, @Share("fuera") LocalBooleanRef fuera) {
		return puede && !fuera.get();
	}
}
