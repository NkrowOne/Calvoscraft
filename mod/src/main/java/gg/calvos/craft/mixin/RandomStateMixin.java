package gg.calvos.craft.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import gg.calvos.craft.ciudad.Terreno;
import net.minecraft.core.HolderGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import net.minecraft.world.level.levelgen.NoiseRouter;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.densityfunction.DensityFunction;
import net.minecraft.world.level.levelgen.densityfunction.DensitySampler;
import net.minecraft.world.level.levelgen.synth.NormalNoise;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(RandomState.class)
abstract class RandomStateMixin {
	@Unique
	private Terreno calvoscraft$terreno;

	@Inject(method = "<init>", at = @At("RETURN"))
	private void calvoscraft$detectarOverworld(
		HolderGetter<NormalNoise> ruidos, long semilla, boolean antiguo, BlockState bloque, int mar, NoiseRouter router, CallbackInfo ci
	) {
		// Nether y End usan el generador antiguo; las dimensiones planas no tienen piedra a nivel 63.
		if (!antiguo && mar == 63) {
			this.calvoscraft$terreno = new Terreno(router);
		}
	}

	/** El agua subterránea calcula por su cuenta a qué altura queda el suelo. Sin esto, junto a la ciudad salen lagos colgados en el aire. */
	@ModifyReturnValue(
		method = "create(Lnet/minecraft/core/HolderGetter;JLnet/minecraft/world/level/levelgen/NoiseGeneratorSettings;)Lnet/minecraft/world/level/levelgen/RandomState;",
		at = @At("RETURN")
	)
	private static RandomState calvoscraft$agua(RandomState estado, HolderGetter<NormalNoise> ruidos, long semilla, NoiseGeneratorSettings ajustes) {
		Terreno terreno = ((RandomStateMixin) (Object) estado).calvoscraft$terreno;
		if (terreno != null) {
			ajustes.aquifers().ifPresent(a -> terreno.cota(a.surfaceLevel()));
		}
		return estado;
	}

	@ModifyReturnValue(method = "getSampler", at = @At("RETURN"))
	private DensitySampler calvoscraft$aplanar(DensitySampler original, DensityFunction funcion) {
		return this.calvoscraft$terreno == null ? original : this.calvoscraft$terreno.envolver(funcion, original);
	}
}
