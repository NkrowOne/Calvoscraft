package gg.calvos.craft.mixin;

import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import gg.calvos.craft.Acuaticas;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.level.NaturalSpawner;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunk;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** No busca sitio para los peces donde no hay agua (ver {@link Acuaticas}). */
@Mixin(NaturalSpawner.class)
abstract class AcuaticasMixin {
	@WrapWithCondition(
		method = "spawnCategoryForChunk",
		at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/NaturalSpawner;spawnCategoryForPosition(Lnet/minecraft/world/entity/MobCategory;Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/level/chunk/ChunkAccess;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/NaturalSpawner$SpawnPredicate;Lnet/minecraft/world/level/NaturalSpawner$AfterSpawnCallback;)V")
	)
	private static boolean calvoscraft$soloConAgua(MobCategory clase, ServerLevel mundo, ChunkAccess chunk, BlockPos sitio, NaturalSpawner.SpawnPredicate prueba, NaturalSpawner.AfterSpawnCallback despues) {
		return !(chunk instanceof LevelChunk c) || !Acuaticas.imposible(clase, mundo, c, sitio.getY());
	}
}
