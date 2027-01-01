package gg.calvos.craft.mixin;

import gg.calvos.craft.cliente.Tambaleo;
import net.minecraft.client.Camera;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/** La cámara se inclina cuando el jugador está mareado (ver Tambaleo). */
@Mixin(Camera.class)
abstract class CameraMixin {
	@ModifyArg(method = "setRotation", at = @At(value = "INVOKE", target = "Lorg/joml/Quaternionf;rotationYXZ(FFF)Lorg/joml/Quaternionf;", remap = false), index = 2)
	private float calvoscraft$vaiven(float giro) {
		return giro + Tambaleo.giro();
	}
}
