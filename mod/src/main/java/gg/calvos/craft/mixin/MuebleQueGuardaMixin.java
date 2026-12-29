package gg.calvos.craft.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import gg.calvos.craft.juego.Proteccion;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Los cajones y las baldas del mod de muebles siguen las mismas reglas que un cofre: sin permiso para construir, decide Proteccion. */
@Pseudo
@Mixin(targets = {"de.tomalbrc.filament.behaviour.decoration.Container", "de.tomalbrc.filament.behaviour.decoration.Showcase"})
abstract class MuebleQueGuardaMixin {
	@Inject(method = "interact", at = @At("HEAD"), cancellable = true)
	private void calvoscraft$conPermiso(ServerPlayer j, InteractionHand mano, Vec3 donde, @Coerce BlockEntity mueble, CallbackInfoReturnable<InteractionResult> r) {
		if (!Proteccion.puedeUsar(j, mueble.getBlockPos())) {
			r.setReturnValue(InteractionResult.PASS);
		}
	}

	/** Su nombre va escrito en inglés en el propio mueble. Solo lo tienen los cajones, no las baldas. */
	@WrapOperation(
		method = "interact", at = @At(value = "INVOKE", target = "Lde/tomalbrc/filament/util/TextUtil;formatText(Ljava/lang/String;)Lnet/minecraft/network/chat/Component;"), require = 0
	)
	private Component calvoscraft$enEspanol(String nombre, Operation<Component> original) {
		return nombre.equals("Dark Oak Chest") ? Component.literal("Cofre de roble oscuro") : original.call(nombre);
	}
}
