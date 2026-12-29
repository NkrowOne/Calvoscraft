package gg.calvos.craft.mixin;

import gg.calvos.craft.cliente.TextosFijos;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/** La lista de dimensiones del mapa del mundo de Xaero. */
@Pseudo
@Mixin(targets = "xaero.map.gui.GuiMapSwitching", remap = false)
abstract class XaeroMapaMixin {
	@ModifyArg(method = "createDimensionDropdown", at = @At(value = "INVOKE", target = "Ljava/util/List;add(Ljava/lang/Object;)Z"), require = 0)
	private Object calvoscraft$dimension(Object nombre) {
		return nombre instanceof String texto ? TextosFijos.dimension(texto) : nombre;
	}
}
