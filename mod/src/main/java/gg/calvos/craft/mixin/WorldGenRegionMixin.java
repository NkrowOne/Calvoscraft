package gg.calvos.craft.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;
import net.minecraft.server.level.WorldGenRegion;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

/** Una sola aldea de Terralith repetía el mismo aviso 44 veces en el registro. De cada estructura basta con el primero. */
@Mixin(WorldGenRegion.class)
abstract class WorldGenRegionMixin {
	@Unique
	private static final Set<String> calvoscraft$AVISADAS = ConcurrentHashMap.newKeySet();

	@Shadow
	private Supplier<String> currentlyGenerating;

	@WrapOperation(method = "warnIfReadOutsideWriteZone", at = @At(value = "INVOKE", target = "Lnet/minecraft/util/Util;logAndPauseIfInIde(Ljava/lang/String;)V"))
	private void calvoscraft$unaVez(String aviso, Operation<Void> original) {
		if (calvoscraft$AVISADAS.add(this.currentlyGenerating == null ? "" : this.currentlyGenerating.get())) {
			original.call(aviso);
		}
	}
}
