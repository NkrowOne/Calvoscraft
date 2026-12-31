package gg.calvos.craft.mixin;

import gg.calvos.craft.juego.Propio;
import java.util.function.Consumer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Las armas especiales se quedan sin durabilidad, pero no se rompen. */
@Mixin(ItemStack.class)
abstract class DesgasteMixin {
	@ModifyVariable(method = "applyDamage", at = @At("HEAD"), argsOnly = true)
	private int calvoscraft$aguanta(int dano, int mismo, ServerPlayer j, Consumer<ItemStack> alRomperse) {
		return Propio.aguanta((ItemStack) (Object) this, dano, j);
	}

	/** Labrar o quitar la corteza, por ejemplo. */
	@Inject(method = "useOn", at = @At("HEAD"), cancellable = true)
	private void calvoscraft$agotada(UseOnContext c, CallbackInfoReturnable<InteractionResult> cir) {
		if (Propio.agotada(c.getPlayer(), (ItemStack) (Object) this)) {
			cir.setReturnValue(InteractionResult.FAIL);
		}
	}
}
