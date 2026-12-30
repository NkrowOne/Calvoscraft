package gg.calvos.craft.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import gg.calvos.craft.juego.Enemigos;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.level.NaturalSpawner;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

/** El recuento que hace el juego en cada turno para saber si aún caben más criaturas. */
@Mixin(NaturalSpawner.SpawnState.class)
abstract class SpawnStateMixin implements Enemigos.Recuento {
	@Unique
	private boolean calvoscraft$menos;

	@Override
	public void calvoscraft$menos() {
		this.calvoscraft$menos = true;
	}

	@ModifyExpressionValue(method = "canSpawnForCategoryGlobal", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/MobCategory;getMaxInstancesPerChunk()I"))
	private int calvoscraft$tope(int tope, MobCategory tipo) {
		return this.calvoscraft$menos && tipo == MobCategory.MONSTER ? Enemigos.tope(tope) : tope;
	}
}
