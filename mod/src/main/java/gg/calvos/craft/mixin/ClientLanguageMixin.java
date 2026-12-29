package gg.calvos.craft.mixin;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.resources.language.ClientLanguage;
import net.minecraft.server.packs.resources.Resource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** Los textos de los mods se aplican por orden alfabético y gana el último. Los de CalvosCraft se aplican al final para corregir los demás, también en el menú principal. */
@Mixin(ClientLanguage.class)
abstract class ClientLanguageMixin {
	@ModifyVariable(method = "appendFrom", at = @At("HEAD"), argsOnly = true)
	private static List<Resource> calvoscraft$alFinal(List<Resource> archivos) {
		List<Resource> orden = new ArrayList<>(archivos.size());
		for (Resource r : archivos) if (!"calvoscraft".equals(r.sourcePackId())) orden.add(r);
		for (Resource r : archivos) if ("calvoscraft".equals(r.sourcePackId())) orden.add(r);
		return orden;
	}
}
