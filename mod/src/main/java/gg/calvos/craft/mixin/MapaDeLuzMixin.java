package gg.calvos.craft.mixin;

import gg.calvos.craft.MapaPorPartes;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import net.minecraft.world.level.chunk.DataLayer;
import net.minecraft.world.level.lighting.DataLayerStorageMap;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** El mapa de la luz se copia con cada cambio: que copiarlo no cueste nada (ver {@link MapaPorPartes}). */
@Mixin(DataLayerStorageMap.class)
abstract class MapaDeLuzMixin {
	@Shadow
	@Final
	@Mutable
	protected Long2ObjectOpenHashMap<DataLayer> map;

	@Inject(method = "<init>", at = @At("RETURN"))
	private void calvoscraft$porPartes(Long2ObjectOpenHashMap<DataLayer> mapa, CallbackInfo ci) {
		if (!(mapa instanceof MapaPorPartes)) {
			this.map = new MapaPorPartes<>(mapa);
		}
	}
}
