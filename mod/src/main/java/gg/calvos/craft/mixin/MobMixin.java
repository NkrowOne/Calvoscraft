package gg.calvos.craft.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import gg.calvos.craft.ciudad.Mandamas;
import gg.calvos.craft.juego.Obra;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.ConversionParams;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Un animal traído de fuera no recoge lo creado en la parcela. */
@Mixin(Mob.class)
abstract class MobMixin {
	/** Se comprueba antes de llamar porque varios animales tienen su propia manera de recoger. */
	@WrapOperation(method = "aiStep", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Mob;pickUpItem(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/entity/item/ItemEntity;)V"))
	private void calvoscraft$delMismoModo(Mob yo, ServerLevel nivel, ItemEntity objeto, Operation<Void> original) {
		if (Obra.iguales(yo, objeto)) {
			original.call(yo, nivel, objeto);
		}
	}

	/** Esquilar, dar de comer o interactuar con lo creado tampoco deja nada en el suelo. */
	@WrapMethod(method = "interact")
	private InteractionResult calvoscraft$trato(Player j, InteractionHand mano, Vec3 donde, Operation<InteractionResult> original) {
		return Obra.actuando((Mob) (Object) this, () -> original.call(j, mano, donde));
	}

	/** Los jefes golpean cuando lo marca su animación. */
	@WrapMethod(method = "doHurtTarget")
	private boolean calvoscraft$golpea(ServerLevel nivel, Entity a, Operation<Boolean> original) {
		return !Mandamas.amaga((Mob) (Object) this, a) && original.call(nivel, a);
	}

	@WrapMethod(method = "convertTo(Lnet/minecraft/world/entity/EntityType;Lnet/minecraft/world/entity/ConversionParams;Lnet/minecraft/world/entity/EntitySpawnReason;Lnet/minecraft/world/entity/ConversionParams$AfterConversion;)Lnet/minecraft/world/entity/Mob;")
	private Mob calvoscraft$cambia(EntityType<?> en, ConversionParams como, EntitySpawnReason motivo, ConversionParams.AfterConversion<?> luego, Operation<Mob> original) {
		return Obra.cambiando((Mob) (Object) this, () -> original.call(en, como, motivo, luego));
	}
}
