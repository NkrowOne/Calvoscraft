package gg.calvos.craft.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import gg.calvos.craft.Autoguardado;
import net.minecraft.server.level.ChunkHolder;
import net.minecraft.world.level.chunk.ChunkAccess;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** La luz que empieza a contar sin haber cambiado no obliga a guardar la zona (ver {@link LuzIniciadaMixin}). */
@Mixin(ChunkHolder.class)
abstract class LuzSinCambiosMixin {
	@WrapOperation(method = "sectionLightChanged", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/chunk/ChunkAccess;markUnsaved()V"))
	private void calvoscraft$siHaCambiado(ChunkAccess trozo, Operation<Void> cambiado) {
		if (!Autoguardado.luzIgual) {
			cambiado.call(trozo);
		}
	}
}
