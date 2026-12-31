package gg.calvos.craft.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import gg.calvos.craft.Alivio;
import java.util.List;
import net.minecraft.server.level.ServerChunkCache;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.level.LocalMobCapCalculator;
import net.minecraft.world.level.NaturalSpawner;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

/** Con el servidor apurado, no se buscan sitios para criaturas nuevas en cada tic (ver {@link Alivio}). */
@Mixin(ServerChunkCache.class)
abstract class AparicionMixin {
	@Shadow
	@Final
	private ServerLevel level;

	@Shadow
	private NaturalSpawner.SpawnState lastSpawnState;

	@WrapOperation(
		method = "tickChunks(Lnet/minecraft/util/profiling/ProfilerFiller;)V",
		at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/NaturalSpawner;createState(ILnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/level/NaturalSpawner$ChunkGetter;Lnet/minecraft/world/level/LocalMobCapCalculator;)Lnet/minecraft/world/level/NaturalSpawner$SpawnState;")
	)
	private NaturalSpawner.SpawnState calvoscraft$sinContar(
		int chunks, ServerLevel mundo, NaturalSpawner.ChunkGetter dame, LocalMobCapCalculator topes, Operation<NaturalSpawner.SpawnState> original
	) {
		return lastSpawnState != null && !Alivio.aparecen(level) ? lastSpawnState : original.call(chunks, mundo, dame, topes);
	}

	@WrapOperation(
		method = "tickChunks(Lnet/minecraft/util/profiling/ProfilerFiller;)V",
		at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/NaturalSpawner;getFilteredSpawningCategories(Lnet/minecraft/world/level/NaturalSpawner$SpawnState;ZZ)Ljava/util/List;")
	)
	private List<MobCategory> calvoscraft$ninguna(NaturalSpawner.SpawnState estado, boolean enemigos, boolean animales, Operation<List<MobCategory>> original) {
		return Alivio.aparecen(level) ? original.call(estado, enemigos, animales) : List.of();
	}
}
