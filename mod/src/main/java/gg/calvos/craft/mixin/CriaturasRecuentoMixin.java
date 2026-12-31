package gg.calvos.craft.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import gg.calvos.craft.CriaturasDelBioma;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.attribute.EnvironmentAttribute;
import net.minecraft.world.attribute.EnvironmentAttributeSystem;
import net.minecraft.world.level.NaturalSpawner;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.MobSpawnSettings;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** El recuento de criaturas de cada tic y la elección de la que sale (ver {@link CriaturasDelBioma}). */
@Mixin(NaturalSpawner.class)
abstract class CriaturasRecuentoMixin {
	@WrapOperation(
		method = "lambda$createState$0",
		at = @At(value = "INVOKE", target = "Lnet/minecraft/world/attribute/EnvironmentAttributeSystem;getValue(Lnet/minecraft/world/attribute/EnvironmentAttribute;Lnet/minecraft/core/BlockPos;)Ljava/lang/Object;")
	)
	private static Object calvoscraft$unaVez(
		EnvironmentAttributeSystem ambiente, EnvironmentAttribute<?> cual, BlockPos p, Operation<Object> original, @Local(argsOnly = true) ServerLevel nivel
	) {
		return CriaturasDelBioma.en(nivel, p, () -> (MobSpawnSettings) original.call(ambiente, cual, p));
	}

	@WrapOperation(
		method = "getRandomSpawnMobAt",
		at = @At(value = "INVOKE", target = "Lnet/minecraft/server/level/ServerLevel;getBiome(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/core/Holder;")
	)
	private static Holder<Biome> calvoscraft$bioma(ServerLevel nivel, BlockPos p, Operation<Holder<Biome>> original) {
		return CriaturasDelBioma.bioma(nivel, p);
	}
}
