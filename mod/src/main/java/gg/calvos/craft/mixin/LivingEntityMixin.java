package gg.calvos.craft.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import gg.calvos.craft.juego.Juegos;
import gg.calvos.craft.juego.Torretas;
import gg.calvos.craft.juego.Obra;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(LivingEntity.class)
abstract class LivingEntityMixin {
	@WrapMethod(method = "hurtServer")
	private boolean calvoscraft$golpe(ServerLevel nivel, DamageSource fuente, float dano, Operation<Boolean> original) {
		LivingEntity yo = (LivingEntity) (Object) this;
		float cuanto = nivel.dimension() == Juegos.MUNDO ? Juegos.dano(yo, fuente, dano) : dano;
		return Obra.golpeado(yo, fuente, () -> original.call(nivel, fuente, cuanto));
	}

	/** Las criaturas de los juegos y las que vence una torreta no sueltan nada. */
	@Inject(method = "dropAllDeathLoot", at = @At("HEAD"), cancellable = true)
	private void calvoscraft$sinBotin(ServerLevel nivel, DamageSource fuente, CallbackInfo ci) {
		if (nivel.dimension() == Juegos.MUNDO || Torretas.sinBotin((LivingEntity) (Object) this, fuente)) {
			ci.cancel();
		}
	}

	/** Desde una parcela no se regalan pociones de modo creativo a quien va a salir a combatir. */
	@Inject(method = "addEffect(Lnet/minecraft/world/effect/MobEffectInstance;Lnet/minecraft/world/entity/Entity;)Z", at = @At("HEAD"), cancellable = true)
	private void calvoscraft$sinRegalos(MobEffectInstance efecto, Entity origen, CallbackInfoReturnable<Boolean> cir) {
		if (Obra.efectoAjeno((LivingEntity) (Object) this, origen)) {
			cir.setReturnValue(false);
		}
	}

	/** Ni armaduras: un dispensador se las pondría a cualquiera que pase por delante. */
	@ModifyReturnValue(method = "canEquipWithDispenser", at = @At("RETURN"))
	private boolean calvoscraft$sinVestir(boolean puede, ItemStack objeto) {
		return puede && !Obra.ajeno((LivingEntity) (Object) this);
	}

	/** Quien mira una partida no estorba: ni se choca con él ni detiene una flecha. */
	@ModifyReturnValue(method = {"isPushable", "isPickable"}, at = @At("RETURN"))
	private boolean calvoscraft$soloMira(boolean si) {
		return si && !Juegos.mira((Entity) (Object) this);
	}

	@ModifyReturnValue(method = "createItemStackToDrop", at = @At("RETURN"))
	private ItemEntity calvoscraft$deQuien(ItemEntity soltado) {
		if (soltado != null && (Object) this instanceof ServerPlayer j) {
			Obra.soltar(j, soltado); // Quien está en modo creativo no llega aquí: ver ServerPlayerMixin.
		}
		return soltado;
	}
}
