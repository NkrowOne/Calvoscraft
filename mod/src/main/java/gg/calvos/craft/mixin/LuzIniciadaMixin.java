package gg.calvos.craft.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import gg.calvos.craft.Autoguardado;
import it.unimi.dsi.fastutil.longs.LongIterator;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.chunk.LightChunkGetter;
import net.minecraft.world.level.lighting.LayerLightSectionStorage;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Cuando se carga un trozo, su luz empieza a contar, y el juego da por cambiados ese trozo y los ocho de alrededor aunque
 * la luz sea la misma que había guardada: cada zona que se lee se vuelve a escribir en el disco, y sus vecinas también.
 * Aquí se separa «empieza a contar» de «ha cambiado»: de lo primero se avisa igual a los jugadores, pero no obliga a
 * guardar. Si después cambia un solo punto de luz, el juego lo anota por su camino de siempre. Va con {@link ZonaLeidaMixin}.
 */
@Mixin(LayerLightSectionStorage.class)
abstract class LuzIniciadaMixin {
	@Shadow
	@Final
	private LightLayer layer;

	@Shadow
	@Final
	protected LightChunkGetter chunkSource;

	@Shadow
	@Final
	protected LongSet sectionsAffectedByLightUpdates;

	// Un solo campo con valor inicial y en una sola línea (ver PlantillasSinUsoMixin). Solo lo toca el hilo de la luz.
	@Unique private final LongSet calvoscraft$iniciadas = new LongOpenHashSet();

	@WrapOperation(method = "initializeSection", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/lighting/LayerLightSectionStorage;markSectionAndNeighborsAsAffected(J)V"))
	private void calvoscraft$iniciada(LayerLightSectionStorage<?> luz, long parte, Operation<Void> cambiada) {
		if (!(this.chunkSource instanceof Autoguardado.LuzIniciada)) {
			cambiada.call(luz, parte);
			return;
		}
		int x = SectionPos.x(parte);
		int y = SectionPos.y(parte);
		int z = SectionPos.z(parte);
		for (int dz = -1; dz <= 1; dz++) {
			for (int dx = -1; dx <= 1; dx++) {
				for (int dy = -1; dy <= 1; dy++) {
					this.calvoscraft$iniciadas.add(SectionPos.asLong(x + dx, y + dy, z + dz));
				}
			}
		}
	}

	@Inject(method = "swapSectionMap", at = @At("HEAD"))
	private void calvoscraft$avisar(CallbackInfo ci) {
		if (this.calvoscraft$iniciadas.isEmpty()) {
			return;
		}
		Autoguardado.LuzIniciada zonas = (Autoguardado.LuzIniciada) this.chunkSource;
		LongIterator partes = this.calvoscraft$iniciadas.iterator();
		while (partes.hasNext()) {
			long parte = partes.nextLong();
			if (!this.sectionsAffectedByLightUpdates.contains(parte)) { // De las que además han cambiado ya avisa el juego.
				zonas.calvoscraft$luzIniciada(this.layer, SectionPos.of(parte));
			}
		}
		this.calvoscraft$iniciadas.clear();
	}
}
