package gg.calvos.craft.mixin;

import gg.calvos.craft.ciudad.Vacas;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.animal.cow.AbstractCow;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Las vacas se acercan a mirar a quien toca un instrumento. Huir, criar y seguir al trigo van antes. */
@Mixin(AbstractCow.class)
abstract class AbstractCowMixin extends Animal {
	private AbstractCowMixin(EntityType<? extends Animal> tipo, Level nivel) {
		super(tipo, nivel);
	}

	@Inject(method = "registerGoals", at = @At("RETURN"))
	private void calvoscraft$musica(CallbackInfo ci) {
		this.goalSelector.addGoal(3, new Vacas.Mirar((AbstractCow) (Object) this));
	}
}
