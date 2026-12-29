package rodaje.mixin;

import net.minecraft.client.Camera;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import rodaje.cliente.Camara;
import rodaje.cliente.Director;

@Mixin(Camera.class)
abstract class CamaraMixin {
	@Shadow @Final private Quaternionf rotation;
	@Shadow @Final private Vector3f forwards;
	@Shadow @Final private Vector3f up;
	@Shadow @Final private Vector3f left;
	@Shadow private int matrixPropertiesDirty;

	@Shadow
	protected abstract void setRotation(float yaw, float pitch);

	@Shadow
	protected abstract void setPosition(double x, double y, double z);

	@Shadow
	public abstract float yRot();

	@Shadow
	public abstract float xRot();

	@Inject(method = "alignWithEntity", at = @At("TAIL"))
	private void rodaje$colocar(float parcial, CallbackInfo ci) {
		Camara.Vista v = Director.vista();
		if (v == null) {
			return;
		}
		if (v.libre) {
			setRotation(v.yaw, v.pitch);
			setPosition(v.x, v.y, v.z);
		} else {
			setRotation(yRot() + v.yaw, xRot() + v.pitch);
		}
		if (v.roll != 0) {
			rotation.rotateZ((float) Math.toRadians(v.roll));
			forwards.set(0, 0, -1).rotate(rotation);
			up.set(0, 1, 0).rotate(rotation);
			left.set(-1, 0, 0).rotate(rotation);
			matrixPropertiesDirty |= 3;
		}
	}

	@Inject(method = "calculateFov", at = @At("RETURN"), cancellable = true)
	private void rodaje$fov(float parcial, CallbackInfoReturnable<Float> cir) {
		Camara.Vista v = Director.vista();
		if (v != null && v.fov > 0) {
			cir.setReturnValue(v.libre ? v.fov : cir.getReturnValue() * v.fov / 70);
		}
	}
}
