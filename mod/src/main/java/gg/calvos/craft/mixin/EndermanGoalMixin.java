package gg.calvos.craft.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import gg.calvos.craft.juego.Proteccion;
import net.minecraft.world.entity.monster.Enderman;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

/** Los endermen no cogen ni dejan bloques dentro de la muralla ni junto a una base protegida. */
@Mixin(targets = {"net.minecraft.world.entity.monster.Enderman$EndermanTakeBlockGoal", "net.minecraft.world.entity.monster.Enderman$EndermanLeaveBlockGoal"}, remap = false)
abstract class EndermanGoalMixin {
	@Shadow(remap = false)
	@Final
	private Enderman enderman;

	@ModifyReturnValue(method = "canUse", at = @At("RETURN"))
	private boolean calvoscraft$enLaCiudadNo(boolean puede) {
		return puede && !Proteccion.ciudad(this.enderman) && !Proteccion.juntoABase(this.enderman);
	}
}
