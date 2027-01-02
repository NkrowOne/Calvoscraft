package gg.calvos.craft.mixin;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Cada mundo crea su terreno en un hilo, pero los planos de las estructuras son los mismos para todos. Lo que se busca en uno
 * se guarda en un mapa: aquí, en uno que admite varios hilos.
 */
@Mixin(StructureTemplate.Palette.class)
abstract class PlanoEnDosMundosMixin {
	@Shadow
	@Final
	@Mutable
	private Map<Block, List<StructureTemplate.StructureBlockInfo>> cache;

	@Inject(method = "<init>", at = @At("TAIL"))
	private void calvoscraft$paraVariosHilos(CallbackInfo ci) {
		this.cache = new ConcurrentHashMap<>();
	}
}
