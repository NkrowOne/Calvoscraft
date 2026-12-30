package gg.calvos.craft.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.sugar.Local;
import gg.calvos.craft.juego.Enemigos;
import gg.calvos.craft.juego.Proteccion;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.NaturalSpawner;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(NaturalSpawner.class)
abstract class NaturalSpawnerMixin {
	/** Algo menos de enemigos que en Minecraft (ver {@link Enemigos}). */
	@ModifyReturnValue(method = "createState", at = @At("RETURN"))
	private static NaturalSpawner.SpawnState calvoscraft$menosEnemigos(NaturalSpawner.SpawnState r, @Local(argsOnly = true) ServerLevel nivel) {
		if (nivel.dimension() == Level.OVERWORLD) {
			((Enemigos.Recuento) r).calvoscraft$menos();
		}
		return r;
	}

	/** Ni monstruos ni animales sueltos dentro de la muralla. */
	@Inject(
		method = "spawnCategoryForPosition(Lnet/minecraft/world/entity/MobCategory;Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/level/chunk/ChunkAccess;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/NaturalSpawner$SpawnPredicate;Lnet/minecraft/world/level/NaturalSpawner$AfterSpawnCallback;)V",
		at = @At("HEAD"),
		cancellable = true
	)
	private static void calvoscraft$ciudadTranquila(
		MobCategory tipo, ServerLevel nivel, net.minecraft.world.level.chunk.ChunkAccess chunk, BlockPos pos, NaturalSpawner.SpawnPredicate p,
		NaturalSpawner.AfterSpawnCallback a, CallbackInfo ci
	) {
		if (Proteccion.ciudad(nivel, pos.getX(), pos.getZ())) {
			ci.cancel();
		}
	}
}
