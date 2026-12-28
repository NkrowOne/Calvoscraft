package gg.calvos.craft.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import gg.calvos.craft.ciudad.Constructor;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.world.level.biome.BiomeManager;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.NoiseChunk;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.blending.Blender;
import net.minecraft.world.level.levelgen.material.rule.MaterialRule;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import net.minecraft.core.Holder;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;

@Mixin(NoiseBasedChunkGenerator.class)
abstract class NoiseBasedChunkGeneratorMixin {
	@Shadow
	public abstract Holder<NoiseGeneratorSettings> generatorSettings();

	/** Sin barrancos ni cuevas talladas que rompan la calle. */
	@WrapMethod(method = "generateCarvers")
	private void calvoscraft$sinCuevas(
		ChunkAccess chunk, Blender mezcla, NoiseChunk ruido, RandomState azar, BiomeManager biomas, WorldGenRegion region, MaterialRule regla, Operation<Void> original
	) {
		boolean overworld = this.generatorSettings().value().seaLevel() == 63;
		if (!overworld || !Constructor.ocupa(chunk.getPos())) {
			original.call(chunk, mezcla, ruido, azar, biomas, region, regla);
		}
	}
}
