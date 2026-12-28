package gg.calvos.craft.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import gg.calvos.craft.ciudad.Constructor;
import net.minecraft.core.RegistryAccess;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.chunk.ChunkGeneratorStructureState;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(ChunkGenerator.class)
abstract class ChunkGeneratorMixin {
	@WrapMethod(method = "applyBiomeDecoration")
	private void calvoscraft$construir(WorldGenLevel nivel, ChunkAccess chunk, StructureManager estructuras, Operation<Void> original) {
		if (nivel.getLevel().dimension() == Level.OVERWORLD && Constructor.ocupa(chunk.getPos())) {
			Constructor.construir(nivel, chunk.getPos());
		} else {
			original.call(nivel, chunk, estructuras);
		}
	}

	@WrapMethod(method = "createStructures")
	private void calvoscraft$sinEstructuras(
		RegistryAccess registros, ChunkGeneratorStructureState estado, StructureManager estructuras, ChunkAccess chunk,
		StructureTemplateManager plantillas, ResourceKey<Level> dimension, Operation<Void> original
	) {
		if (dimension != Level.OVERWORLD || !Constructor.cercaDeCiudad(chunk.getPos())) {
			original.call(registros, estado, estructuras, chunk, plantillas, dimension);
		}
	}
}
