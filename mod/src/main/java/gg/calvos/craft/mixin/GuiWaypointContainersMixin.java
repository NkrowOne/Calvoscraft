package gg.calvos.craft.mixin;

import gg.calvos.craft.cliente.CalvosCraftCliente;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/**
 * Xaero tapa las direcciones de los servidores y la nuestra queda en «-.c-.gg». En sus listas pone aquí «CalvosCraft».
 * Es solo el texto: la carpeta donde se guardan los mapas y las marcas sigue siendo la misma.
 */
@Pseudo
@Mixin(targets = "xaero.common.gui.GuiWaypointContainers", remap = false)
abstract class GuiWaypointContainersMixin {
	@ModifyArg(method = "<init>", at = @At(value = "INVOKE", target = "Lxaero/lib/common/util/KeySortableByOther;<init>(Ljava/lang/Object;[Ljava/lang/Comparable;)V"), index = 1, require = 0)
	private Comparable<?>[] calvoscraft$nombre(Object carpeta, Comparable<?>[] orden) {
		if (orden.length == 3 && ("Multiplayer_" + CalvosCraftCliente.DIRECCION).equalsIgnoreCase(String.valueOf(carpeta))) {
			orden[2] = "CalvosCraft";
		}
		return orden;
	}
}
