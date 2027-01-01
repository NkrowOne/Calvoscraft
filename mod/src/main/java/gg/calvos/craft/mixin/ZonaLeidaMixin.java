package gg.calvos.craft.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;
import it.unimi.dsi.fastutil.longs.LongSets;
import net.minecraft.SharedConstants;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.ai.village.poi.PoiManager;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.ImposterProtoChunk;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.chunk.UpgradeData;
import net.minecraft.world.level.chunk.storage.RegionStorageInfo;
import net.minecraft.world.level.chunk.storage.SerializableChunkData;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * El juego da por cambiado cada trozo que lee del disco y lo vuelve a guardar tal cual: al entrar un jugador o al viajar por
 * terreno ya creado, miles de guardados que no guardan nada nuevo. Aquí, un trozo terminado que se ha leído sin tener que
 * arreglarle nada sigue como guardado hasta que cambie de verdad. Los que están a medio crear se dejan como estaban: lo
 * que les añaden los trozos vecinos no avisa de que hay que guardarlos.
 */
@Mixin(ChunkMap.class)
abstract class ZonaLeidaMixin {
	/** Los trozos de una versión anterior del juego, que se han puesto al día al leerlos: esos sí se guardan. */
	@Unique
	private final LongSet calvoscraft$antiguos = LongSets.synchronize(new LongOpenHashSet());

	@Inject(method = "upgradeChunkTag(Lnet/minecraft/nbt/CompoundTag;)Lnet/minecraft/nbt/CompoundTag;", at = @At("HEAD"))
	private void calvoscraft$antiguo(CompoundTag trozo, CallbackInfoReturnable<CompoundTag> cir) {
		if (NbtUtils.getDataVersion(trozo) != SharedConstants.getCurrentVersion().dataVersion().version()) {
			this.calvoscraft$antiguos.add(ChunkPos.pack(trozo.getIntOr("xPos", 0), trozo.getIntOr("zPos", 0)));
		}
	}

	@WrapOperation(
		method = "lambda$scheduleChunkLoad$3",
		at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/chunk/storage/SerializableChunkData;read(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/entity/ai/village/poi/PoiManager;Lnet/minecraft/world/level/chunk/storage/RegionStorageInfo;Lnet/minecraft/world/level/ChunkPos;)Lnet/minecraft/world/level/chunk/ProtoChunk;")
	)
	private ProtoChunk calvoscraft$soloLeido(SerializableChunkData datos, ServerLevel nivel, PoiManager lugares, RegionStorageInfo archivo, ChunkPos pos, Operation<ProtoChunk> leer) {
		ProtoChunk trozo = leer.call(datos, nivel, lugares, archivo, pos);
		boolean antiguo = this.calvoscraft$antiguos.remove(pos.pack());
		if (!antiguo && trozo instanceof ImposterProtoChunk terminado && calvoscraft$igualQueEnDisco(datos, pos)) {
			terminado.getWrapped().tryMarkSaved();
		}
		return trozo;
	}

	/**
	 * Nada de lo que el juego arregla al leer: sitio equivocado, luz, alturas, criaturas del formato antiguo… Los retoques que
	 * un trozo recién creado deja para cuando se acerque un jugador no cuentan: {@link RetoquesHechosMixin} lo da por cambiado al hacerlos.
	 */
	@Unique
	private static boolean calvoscraft$igualQueEnDisco(SerializableChunkData datos, ChunkPos pos) {
		return pos.equals(datos.chunkPos()) && datos.lightCorrect() && datos.upgradeData() == UpgradeData.EMPTY && datos.blendingData() == null
			&& datos.belowZeroRetrogen() == null && datos.entities().isEmpty() && datos.heightmaps().keySet().containsAll(datos.chunkStatus().heightmapsAfter());
	}
}
