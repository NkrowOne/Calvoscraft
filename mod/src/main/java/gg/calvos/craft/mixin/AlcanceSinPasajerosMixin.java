package gg.calvos.craft.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

/**
 * Hasta dónde se ve algo depende también de quién va montado encima. Minecraft lo recorre siempre, y casi nada lleva a nadie:
 * las figuras de la ciudad, nunca. Sin pasajeros, la respuesta es la de siempre y no hay nada que recorrer.
 */
@Mixin(targets = "net.minecraft.server.level.ChunkMap$TrackedEntity")
abstract class AlcanceSinPasajerosMixin {
	@Shadow @Final private Entity entity;
	@Shadow @Final private int range;

	@Shadow
	private int scaledRange(int alcance) {
		throw new AssertionError();
	}

	@WrapMethod(method = "getEffectiveRange")
	private int calvoscraft$sinPasajeros(Operation<Integer> original) {
		return this.entity.isVehicle() ? original.call() : this.scaledRange(this.range);
	}
}
