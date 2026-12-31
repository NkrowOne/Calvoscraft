package gg.calvos.craft.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import gg.calvos.craft.CriaturasDelBioma;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.attribute.EnvironmentAttribute;
import net.minecraft.world.attribute.EnvironmentAttributeSystem;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.MobSpawnSettings;
import net.minecraft.world.level.chunk.ChunkGenerator;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Qué criatura puede salir en un punto (ver {@link CriaturasDelBioma}). */
@Mixin(ChunkGenerator.class)
abstract class CriaturasDelSitioMixin {
	@WrapOperation(
		method = "getMobsAt",
		at = @At(value = "INVOKE", target = "Lnet/minecraft/world/attribute/EnvironmentAttributeSystem;getValue(Lnet/minecraft/world/attribute/EnvironmentAttribute;Lnet/minecraft/core/BlockPos;)Ljava/lang/Object;")
	)
	private Object calvoscraft$unaVez(
		EnvironmentAttributeSystem ambiente, EnvironmentAttribute<?> cual, BlockPos p, Operation<Object> original, @Local(argsOnly = true) Level nivel
	) {
		return nivel instanceof ServerLevel s ? CriaturasDelBioma.en(s, p, () -> (MobSpawnSettings) original.call(ambiente, cual, p)) : original.call(ambiente, cual, p);
	}
}
