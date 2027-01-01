package gg.calvos.craft.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import gg.calvos.craft.ciudad.TextosBedrock;
import gg.calvos.craft.juego.Contrarreloj;
import gg.calvos.craft.juego.Obra;
import gg.calvos.craft.juego.Cruce;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.PortalProcessor;
import net.minecraft.world.entity.item.ItemEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Lo creado en una parcela tampoco sale de ella por un portal. Y cruzarlo no detiene el servidor. */
@Mixin(Entity.class)
abstract class EntityMixin {
	/** Ni deja nada en el suelo. */
	@Inject(
		method = "spawnAtLocation(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/phys/Vec3;)Lnet/minecraft/world/entity/item/ItemEntity;",
		at = @At("HEAD"), cancellable = true
	)
	private void calvoscraft$sinSoltar(CallbackInfoReturnable<ItemEntity> cir) {
		if (Obra.sueltaNada((Entity) (Object) this)) {
			cir.setReturnValue(null);
		}
	}

	/** En Bedrock los textos flotantes se ven a través de las paredes: los que están tapados no se mandan. Y quien corre una contrarreloj no choca con los demás. */
	@ModifyReturnValue(method = "broadcastToPlayer", at = @At("RETURN"))
	private boolean calvoscraft$sinTextosTapados(boolean ve, ServerPlayer j) {
		return ve && !((Object) this instanceof Display.TextDisplay t && TextosBedrock.tapado(t, j)) && !Contrarreloj.tapa((Entity) (Object) this, j);
	}

	/** Lo que suelta un animal de supervivencia dentro de una parcela lo puede recoger quien lo trajo. */
	@ModifyReturnValue(
		method = "spawnAtLocation(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/phys/Vec3;)Lnet/minecraft/world/entity/item/ItemEntity;",
		at = @At("RETURN")
	)
	private ItemEntity calvoscraft$suyo(ItemEntity soltado) {
		if (soltado != null && Obra.suyoAqui((Entity) (Object) this)) {
			Obra.soltar(soltado);
		}
		return soltado;
	}

	@ModifyReturnValue(method = "canUsePortal", at = @At("RETURN"))
	private boolean calvoscraft$sinPortales(boolean puede) {
		return puede && !Obra.creada((Entity) (Object) this);
	}

	@WrapOperation(
		method = "handlePortal",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/world/entity/PortalProcessor;processPortalTeleportation(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/entity/Entity;Z)Z"
		)
	)
	private boolean calvoscraft$alOtroLado(PortalProcessor paso, ServerLevel nivel, Entity quien, boolean puede, Operation<Boolean> original) {
		return Cruce.cruzar(paso, nivel, quien, puede, original.call(paso, nivel, quien, puede));
	}
}
