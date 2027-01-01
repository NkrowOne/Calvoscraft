package gg.calvos.craft.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;

/** Con más de 27 remitentes, el botón de pasar página iba a un hueco que esa ventana no tiene, y fallaba al abrirla: va debajo de la lista, en el centro. */
@Pseudo
@Mixin(targets = "eu.pb4.polydecorations.block.item.MailboxBlockEntity$SelectorGui", remap = false)
abstract class BuzonMixin {
	@ModifyConstant(method = "drawUi", constant = @Constant(intValue = 48))
	private int calvoscraft$dentro(int hueco) {
		return 31;
	}
}
