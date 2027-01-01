package gg.calvos.craft.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import gg.calvos.craft.Plantillas;
import java.util.Map;
import java.util.Optional;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * El juego se queda para siempre con el plano de cada estructura que ha usado: con los mods hay miles, y la memoria ocupada
 * crece cada día que pasa encendido. Los que no se piden en un rato se sueltan y, si vuelven a hacer falta, se leen otra vez
 * (ver {@link Plantillas.Uso}).
 */
@Mixin(StructureTemplateManager.class)
abstract class PlantillasSinUsoMixin implements Plantillas.Sueltas {
	@Shadow
	@Final
	private Map<Identifier, Optional<StructureTemplate>> structureRepository;

	// Un solo campo con valor inicial y en una sola línea: con dos, Mixin deja el primero sin valor.
	@Unique private final Plantillas.Uso calvoscraft$uso = new Plantillas.Uso();

	@Inject(method = "get", at = @At("HEAD"))
	private void calvoscraft$pedida(Identifier id, CallbackInfoReturnable<Optional<StructureTemplate>> cir) {
		this.calvoscraft$uso.pedida(id);
	}

	@ModifyReturnValue(method = "tryLoad", at = @At("RETURN"))
	private Optional<StructureTemplate> calvoscraft$leida(Optional<StructureTemplate> plano) {
		plano.ifPresent(this.calvoscraft$uso::leida);
		return plano;
	}

	@Override
	public int calvoscraft$soltar() {
		return this.calvoscraft$uso.soltar(this.structureRepository);
	}
}
