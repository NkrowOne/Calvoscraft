package gg.calvos.craft.mixin;

import gg.calvos.craft.cliente.Plano;
import gg.calvos.craft.cliente.Tambaleo;
import net.minecraft.client.Camera;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** La cámara se inclina cuando el jugador está mareado (ver Tambaleo) y, mientras toca una canción con la guitarra, se pone delante de él (ver Plano). */
@Mixin(Camera.class)
abstract class CameraMixin {
	@Shadow
	private Entity entity;

	@Shadow
	protected abstract void setRotation(float gira, float baja);

	@Shadow
	protected abstract void setPosition(Vec3 donde);

	@ModifyArg(method = "setRotation", at = @At(value = "INVOKE", target = "Lorg/joml/Quaternionf;rotationYXZ(FFF)Lorg/joml/Quaternionf;", remap = false), index = 2)
	private float calvoscraft$vaiven(float giro) {
		return giro + Tambaleo.giro();
	}

	@Inject(method = "alignWithEntity", at = @At("TAIL"))
	private void calvoscraft$concierto(float tic, CallbackInfo ci) {
		Plano.Vista v = Plano.vista(this.entity, tic);
		if (v != null) {
			this.setRotation(v.gira(), v.baja());
			this.setPosition(v.desde());
		}
	}

	@Inject(method = "calculateFov", at = @At("RETURN"), cancellable = true)
	private void calvoscraft$abarca(float tic, CallbackInfoReturnable<Float> ci) {
		ci.setReturnValue(Plano.abarca(ci.getReturnValueF()));
	}
}
